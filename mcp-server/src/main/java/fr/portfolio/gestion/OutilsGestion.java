package fr.portfolio.gestion;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import fr.portfolio.gestion.GestionRepository.Contrat;
import fr.portfolio.gestion.GestionRepository.Sinistre;
import fr.portfolio.gestion.GestionRepository.Tache;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * Les trois outils exposés par le protocole MCP. N'importe quel client MCP peut les découvrir et les
 * appeler. Les descriptions comptent : c'est grâce à elles que le modèle choisit le bon outil.
 */
@Component
class OutilsGestion {

	private final GestionRepository gestion;

	OutilsGestion(GestionRepository gestion) {
		this.gestion = gestion;
	}

	@McpTool(name = "rechercherContrat",
			description = "Recherche des contrats d'assurance par numéro (CTR-1001) ou par nom d'assuré. 10 résultats au maximum.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	List<Contrat> rechercherContrat(
			@McpToolParam(description = "Numéro de contrat ou nom de l'assuré") String recherche) {
		String texte = recherche.strip();
		if (texte.length() < 2) {
			throw new IllegalArgumentException("La recherche doit contenir au moins 2 caractères.");
		}
		return gestion.rechercherContrats(texte);
	}

	@McpTool(name = "consulterSinistre",
			description = "Donne le détail d'un sinistre : assuré, contrat, nature, date, montant estimé, statut et description.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	Sinistre consulterSinistre(@McpToolParam(description = "Numéro du sinistre, par exemple SIN-2001") String numero) {
		return gestion.trouverSinistre(numero.strip())
			.orElseThrow(() -> new IllegalArgumentException("Aucun sinistre ne porte le numéro " + numero + "."));
	}

	@McpTool(name = "creerTache",
			description = "Crée une tâche de suivi sur un sinistre. Modifie les données : à appeler seulement après l'accord d'une personne.",
			annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true,
					openWorldHint = false))
	Tache creerTache(@McpToolParam(description = "Numéro du sinistre") String numeroSinistre,
			@McpToolParam(description = "Action à faire, 120 caractères au maximum") String titre,
			@McpToolParam(description = "Date limite au format AAAA-MM-JJ") String echeance,
			@McpToolParam(description = "Identifiant unique de la demande : deux appels avec la même clé créent une seule tâche") String cleIdempotence) {
		if (titre.isBlank() || titre.length() > 120) {
			throw new IllegalArgumentException("Le titre doit contenir entre 1 et 120 caractères.");
		}
		if (cleIdempotence.isBlank() || cleIdempotence.length() > 64) {
			throw new IllegalArgumentException("La clé doit contenir entre 1 et 64 caractères.");
		}
		LocalDate date;
		try {
			date = LocalDate.parse(echeance);
		}
		catch (DateTimeParseException e) {
			throw new IllegalArgumentException("L'échéance doit être au format AAAA-MM-JJ.");
		}
		Sinistre sinistre = consulterSinistre(numeroSinistre);
		return gestion.creerTache(cleIdempotence, sinistre.numero(), titre.strip(), date);
	}

}
