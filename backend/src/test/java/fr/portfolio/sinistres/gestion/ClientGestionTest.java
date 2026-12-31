package fr.portfolio.sinistres.gestion;

import java.util.List;
import java.util.Map;

import fr.portfolio.sinistres.gestion.ClientGestion.DemandeRefuseeException;
import fr.portfolio.sinistres.gestion.ClientGestion.GestionIndisponibleException;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ListToolsResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class ClientGestionTest {

	private final McpSyncClient mcp = mock();

	private final ClientGestion gestion = new ClientGestion(List.of(mcp));

	@Test
	void neDonneAuModeleQueLesOutilsAutorises() {
		ListToolsResult annonces = mock();
		given(annonces.tools()).willReturn(List.of(outil("consulterSinistre"), outil("creerTache"), outil("nouvelOutil")));
		given(mcp.listTools()).willReturn(annonces);

		assertThat(gestion.outilsDuModele()).extracting(o -> o.getToolDefinition().name())
			.containsExactly("consulterSinistre");
	}

	@Test
	void continueSansOutilsSiLeServeurEstArrete() {
		given(mcp.listTools()).willThrow(new RuntimeException("arrêté"));

		assertThat(gestion.outilsDuModele()).isEmpty();
	}

	@Test
	void reessaieUneFoisPuisSignaleLaPanne() {
		CallToolResult reponse = CallToolResult.builder().addTextContent("ok").isError(false).build();
		given(mcp.callTool(any())).willThrow(new RuntimeException("session expirée")).willReturn(reponse);
		assertThat(gestion.consulterSinistre("SIN-2001")).isEqualTo("ok");

		given(mcp.callTool(any())).willThrow(new RuntimeException("arrêté"));
		assertThatThrownBy(() -> gestion.consulterSinistre("SIN-2001"))
			.isInstanceOf(GestionIndisponibleException.class);
	}

	@Test
	void distingueUnRefusDUnePanne() {
		given(mcp.callTool(any()))
			.willReturn(CallToolResult.builder().addTextContent("inconnu").isError(true).build());

		assertThatThrownBy(() -> gestion.consulterSinistre("SIN-9")).isInstanceOf(DemandeRefuseeException.class)
			.hasMessage("inconnu");
	}

	private static Tool outil(String nom) {
		return Tool.builder(nom, Map.of("type", "object")).build();
	}

}
