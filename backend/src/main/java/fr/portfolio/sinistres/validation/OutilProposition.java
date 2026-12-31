package fr.portfolio.sinistres.validation;

import java.time.LocalDate;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Outil local donné au modèle à la place de creerTache : il propose, une personne décide. */
@Component
public class OutilProposition {

	public static final String QUESTION = "question";

	private final PropositionService service;

	public OutilProposition(PropositionService service) {
		this.service = service;
	}

	@Tool(description = "Propose une tâche de suivi sur un sinistre. La tâche n'est PAS créée : un gestionnaire doit d'abord l'approuver dans l'onglet « À valider ». À utiliser seulement si l'utilisateur demande une tâche, un rappel ou une relance.")
	String proposerTache(@ToolParam(description = "Numéro du sinistre, par exemple SIN-2001") String numeroSinistre,
			@ToolParam(description = "Action à faire, 120 caractères au maximum") String titre,
			@ToolParam(description = "Date limite au format AAAA-MM-JJ") String echeance,
			@ToolParam(description = "Pourquoi cette tâche est utile, en une phrase") String motif, ToolContext contexte) {
		Proposition proposition = service.proposer(numeroSinistre, titre, LocalDate.parse(echeance), motif,
				(String) contexte.getContext().get(QUESTION));
		return "Proposition enregistrée pour %s, en attente d'approbation. La tâche n'est pas encore créée."
			.formatted(proposition.numeroSinistre());
	}

}
