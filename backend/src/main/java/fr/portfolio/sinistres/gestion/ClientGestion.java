package fr.portfolio.sinistres.gestion;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.mcp.SyncMcpToolCallback;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

/** Seul point de contact avec le serveur MCP de gestion. */
@Service
public class ClientGestion {

	/**
	 * Liste blanche des outils donnés au modèle. creerTache n'y est pas : le modèle ne peut donc pas
	 * modifier les données, même si un texte malveillant le lui demande.
	 */
	static final Set<String> OUTILS_DU_MODELE = Set.of("rechercherContrat", "consulterSinistre");

	private static final Logger log = LoggerFactory.getLogger(ClientGestion.class);

	private final McpSyncClient mcp;

	public ClientGestion(List<McpSyncClient> clients) {
		this.mcp = clients.get(0);
	}

	/** Si le serveur MCP est arrêté, l'assistant continue à répondre à partir des documents. */
	public List<ToolCallback> outilsDuModele() {
		try {
			return avecNouvelEssai(mcp::listTools)
				.tools()
				.stream()
				.filter(outil -> OUTILS_DU_MODELE.contains(outil.name()))
				.<ToolCallback>map(outil -> SyncMcpToolCallback.builder().mcpClient(mcp).tool(outil).build())
				.toList();
		}
		catch (RuntimeException e) {
			log.warn("Serveur MCP indisponible, réponse sans outils : {}", e.getMessage());
			return List.of();
		}
	}

	public String consulterSinistre(String numero) {
		return appeler("consulterSinistre", Map.of("numero", numero));
	}

	public String creerTache(String cleIdempotence, String numeroSinistre, String titre, LocalDate echeance) {
		return appeler("creerTache", Map.of("numeroSinistre", numeroSinistre, "titre", titre, "echeance",
				echeance.toString(), "cleIdempotence", cleIdempotence));
	}

	private String appeler(String outil, Map<String, Object> arguments) {
		CallToolResult resultat;
		try {
			resultat = avecNouvelEssai(
					() -> mcp.callTool(CallToolRequest.builder(outil).arguments(arguments).build()));
		}
		catch (RuntimeException e) {
			throw new GestionIndisponibleException(e);
		}
		String texte = resultat.content()
			.stream()
			.filter(TextContent.class::isInstance)
			.map(contenu -> ((TextContent) contenu).text())
			.collect(Collectors.joining("\n"));
		if (Boolean.TRUE.equals(resultat.isError())) {
			throw new DemandeRefuseeException(texte);
		}
		return texte;
	}

	/**
	 * Après un redémarrage du serveur MCP, l'ancienne session est refusée une fois puis renouvelée.
	 * Réessayer est sans risque : les outils lisent des données, ou utilisent une clé d'idempotence.
	 */
	private static <T> T avecNouvelEssai(Supplier<T> appel) {
		try {
			return appel.get();
		}
		catch (RuntimeException e) {
			log.info("Nouvel essai de l'appel MCP : {}", e.getMessage());
			return appel.get();
		}
	}

	/** Le serveur a répondu « non » : rien n'a été fait. */
	public static class DemandeRefuseeException extends RuntimeException {

		public DemandeRefuseeException(String message) {
			super(message);
		}

	}

	/** Pas de réponse : on ne sait pas si l'action a été faite. */
	public static class GestionIndisponibleException extends RuntimeException {

		public GestionIndisponibleException(Throwable cause) {
			super("Le serveur de gestion ne répond pas.", cause);
		}

	}

}
