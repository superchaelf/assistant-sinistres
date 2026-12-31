package fr.portfolio.gestion;

import java.util.Map;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Appelle le serveur comme le ferait un vrai client MCP, par HTTP. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = "spring.datasource.url=jdbc:h2:mem:gestion;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
class ServeurMcpTest {

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	private McpSyncClient client;

	@BeforeEach
	void connecter() {
		client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port).build()).build();
		client.initialize();
	}

	@AfterEach
	void fermer() {
		client.close();
	}

	@Test
	void annonceTroisOutilsDontUnSeulModifieLesDonnees() {
		assertThat(client.listTools().tools()).extracting(Tool::name)
			.containsExactlyInAnyOrder("rechercherContrat", "consulterSinistre", "creerTache");
		assertThat(client.listTools().tools()).filteredOn(t -> !t.annotations().readOnlyHint())
			.extracting(Tool::name)
			.containsExactly("creerTache");
	}

	@Test
	void rechercheParNomSansTenirCompteDesMajuscules() {
		assertThat(texte(appeler("rechercherContrat", Map.of("recherche", "martin")))).contains("CTR-1001", "CTR-1002")
			.doesNotContain("Benali");
	}

	@Test
	void signaleUnSinistreInconnu() {
		CallToolResult resultat = appeler("consulterSinistre", Map.of("numero", "SIN-9999"));

		assertThat(resultat.isError()).isTrue();
		assertThat(texte(resultat)).contains("SIN-9999");
	}

	@Test
	void creeUneSeuleTachePourLaMemeCle() {
		Map<String, Object> demande = Map.of("numeroSinistre", "sin-2001", "titre", "Relancer l'assuré", "echeance",
				"2027-01-15", "cleIdempotence", "abc");

		String premiere = texte(appeler("creerTache", demande));

		assertThat(premiere).contains("SIN-2001", "2027-01-15");
		assertThat(texte(appeler("creerTache", demande))).isEqualTo(premiere);
		assertThat(jdbc.sql("SELECT count(*) FROM gestion.tache").query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void refuseUneDateInvalide() {
		assertThat(appeler("creerTache",
				Map.of("numeroSinistre", "SIN-2001", "titre", "x", "echeance", "demain", "cleIdempotence", "z"))
			.isError()).isTrue();
	}

	private CallToolResult appeler(String outil, Map<String, Object> arguments) {
		return client.callTool(CallToolRequest.builder(outil).arguments(arguments).build());
	}

	private static String texte(CallToolResult resultat) {
		return ((TextContent) resultat.content().get(0)).text();
	}

}
