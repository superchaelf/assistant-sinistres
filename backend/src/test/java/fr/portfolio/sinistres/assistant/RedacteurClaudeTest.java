package fr.portfolio.sinistres.assistant;

import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import fr.portfolio.sinistres.gestion.ClientGestion;
import fr.portfolio.sinistres.recherche.Source;
import fr.portfolio.sinistres.validation.OutilProposition;
import fr.portfolio.sinistres.validation.Proposition;
import fr.portfolio.sinistres.validation.Proposition.Statut;
import fr.portfolio.sinistres.validation.PropositionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Vérifie la requête envoyée à Claude avec un faux serveur : aucun appel réel, aucun coût. */
class RedacteurClaudeTest {

	private static final List<Source> SOURCES = List.of(new Source(1, "Contrat vol", "Franchise", "300 euros.", 0.9));

	private final List<String> requetes = new CopyOnWriteArrayList<>();

	private final ClientGestion gestion = mock();

	private final PropositionService propositions = mock();

	private boolean demanderUnOutil;

	private String finDeReponse = "end_turn";

	private HttpServer serveur;

	private RedacteurClaude redacteur;

	@BeforeEach
	void demarrer() throws Exception {
		serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		serveur.createContext("/v1/messages", echange -> {
			requetes.add(new String(echange.getRequestBody().readAllBytes(), UTF_8));
			byte[] corps = (demanderUnOutil && requetes.size() == 1 ? appelOutil() : reponse()).getBytes(UTF_8);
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
		redacteur = new RedacteurClaude(ChatClient.builder(AnthropicChatModel.builder().options(options).build()), gestion,
				new OutilProposition(propositions));
	}

	@AfterEach
	void arreter() {
		serveur.stop(0);
	}

	@Test
	void envoieLesSourcesEtAssembleLaReponse() {
		String texte = String.join("", redacteur.rediger("Quelle {franchise} ?", SOURCES).collectList().block());

		assertThat(texte).isEqualTo("300 euros [1]");
		assertThat(requetes.get(0)).contains("claude-opus-5-6", "300 euros.", "Quelle {franchise} ?", "CE Assurances")
			.contains("\"stream\":true")
			.doesNotContain("temperature", "top_p", "top_k");
	}

	@Test
	void signaleUnRefus() {
		finDeReponse = "refusal";

		assertThat(String.join("", redacteur.rediger("?", SOURCES).collectList().block())).contains("refusé");
	}

	@Test
	void enregistreUnePropositionSansCreerLaTache() {
		demanderUnOutil = true;
		LocalDate echeance = LocalDate.of(2027, 1, 15);
		given(propositions.proposer("SIN-2001", "Relancer", echeance, "Pièces manquantes", "Relance SIN-2001"))
			.willReturn(new Proposition(UUID.randomUUID(), "SIN-2001", "Relancer", echeance, "Pièces manquantes",
					"Relance SIN-2001", Statut.EN_ATTENTE, null, null));

		String texte = String.join("", redacteur.rediger("Relance SIN-2001", List.of()).collectList().block());

		assertThat(texte).isEqualTo("300 euros [1]");
		assertThat(requetes).hasSize(2);
		// Claude ne connaît que l'outil de proposition, jamais celui qui crée la tâche.
		assertThat(requetes.get(0)).contains("proposerTache").doesNotContain("creerTache");
		// Le résultat de l'outil et le bloc de réflexion signé sont renvoyés à Claude.
		assertThat(requetes.get(1)).contains("tool_result", "en attente d'approbation", "signature-test");
		verify(gestion, never()).creerTache(any(), any(), any(), any());
	}

	private String appelOutil() {
		return """
				event: message_start
				data: {"type":"message_start","message":{"id":"msg_0","type":"message","role":"assistant","model":"claude-opus-5-6","content":[],"stop_reason":null,"stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":1}}}

				event: content_block_start
				data: {"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}

				event: content_block_delta
				data: {"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"signature-test"}}

				event: content_block_stop
				data: {"type":"content_block_stop","index":0}

				event: content_block_start
				data: {"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"proposerTache","input":{}}}

				event: content_block_delta
				data: {"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"{\\"numeroSinistre\\":\\"SIN-2001\\",\\"titre\\":\\"Relancer\\",\\"echeance\\":\\"2027-01-15\\",\\"motif\\":\\"Pièces manquantes\\"}"}}

				event: content_block_stop
				data: {"type":"content_block_stop","index":1}

				event: message_delta
				data: {"type":"message_delta","delta":{"stop_reason":"tool_use","stop_sequence":null},"usage":{"output_tokens":5}}

				event: message_stop
				data: {"type":"message_stop"}

				""";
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
