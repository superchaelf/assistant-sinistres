package fr.portfolio.sinistres.assistant;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import fr.portfolio.sinistres.recherche.Source;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/** Vérifie la requête envoyée à Claude avec un faux serveur : aucun appel réel, aucun coût. */
class RedacteurClaudeTest {

	private static final List<Source> SOURCES = List.of(new Source(1, "Contrat vol", "Franchise", "300 euros.", 0.9));

	private final AtomicReference<String> requete = new AtomicReference<>();

	private String finDeReponse = "end_turn";

	private HttpServer serveur;

	private RedacteurClaude redacteur;

	@BeforeEach
	void demarrer() throws Exception {
		serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		serveur.createContext("/v1/messages", echange -> {
			requete.set(new String(echange.getRequestBody().readAllBytes(), UTF_8));
			byte[] corps = reponse().getBytes(UTF_8);
			echange.getResponseHeaders().add("Content-Type", "text/event-stream");
			echange.sendResponseHeaders(200, corps.length);
			echange.getResponseBody().write(corps);
			echange.close();
		});
		serveur.start();
		var options = AnthropicChatOptions.builder()
			.baseUrl("http://127.0.0.1:" + serveur.getAddress().getPort())
			.apiKey("cle-de-test")
			.model("claude-opus-5-6")
			.maxTokens(16000)
			.build();
		redacteur = new RedacteurClaude(ChatClient.builder(AnthropicChatModel.builder().options(options).build()));
	}

	@AfterEach
	void arreter() {
		serveur.stop(0);
	}

	@Test
	void envoieLesSourcesEtAssembleLaReponse() {
		String texte = String.join("", redacteur.rediger("Quelle {franchise} ?", SOURCES).collectList().block());

		assertThat(texte).isEqualTo("300 euros [1]");
		assertThat(requete.get()).contains("claude-opus-5-6", "300 euros.", "Quelle {franchise} ?", "CE Assurances")
			.contains("\"stream\":true")
			.doesNotContain("temperature", "top_p", "top_k");
	}

	@Test
	void signaleUnRefus() {
		finDeReponse = "refusal";

		assertThat(String.join("", redacteur.rediger("?", SOURCES).collectList().block())).contains("refusé");
	}

	private String reponse() {
		return """
				event: message_start
				data: {"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}

				event: content_block_start
				data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}

				event: content_block_delta
				data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"300 euros"}}

				event: content_block_delta
				data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":" [1]"}}

				event: content_block_stop
				data: {"type":"content_block_stop","index":0}

				event: message_delta
				data: {"type":"message_delta","delta":{"stop_reason":"%s","stop_sequence":null},"usage":{"output_tokens":5}}

				event: message_stop
				data: {"type":"message_stop"}

				""".formatted(finDeReponse);
	}

}
