package fr.portfolio.sinistres.validation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Tâche proposée par l'assistant. Elle n'existe dans le système de gestion qu'une fois approuvée. */
public record Proposition(UUID id, String numeroSinistre, String titre, LocalDate echeance, String motif,
		String question, Statut statut, OffsetDateTime creeeLe, OffsetDateTime decideeLe) {

	/** EN_COURS : approuvée, mais création non confirmée. On peut réessayer, plus refuser. */
	public enum Statut {

		EN_ATTENTE, EN_COURS, APPROUVEE, REFUSEE

	}

}
