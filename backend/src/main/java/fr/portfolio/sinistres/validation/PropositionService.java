package fr.portfolio.sinistres.validation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import fr.portfolio.sinistres.gestion.ClientGestion;
import fr.portfolio.sinistres.gestion.ClientGestion.DemandeRefuseeException;
import fr.portfolio.sinistres.validation.Proposition.Statut;

import org.springframework.stereotype.Service;

@Service
public class PropositionService {

	private final PropositionRepository propositions;

	private final ClientGestion gestion;

	public PropositionService(PropositionRepository propositions, ClientGestion gestion) {
		this.propositions = propositions;
		this.gestion = gestion;
	}

	/** Enregistre la demande, sans rien créer dans le système de gestion. */
	public Proposition proposer(String numeroSinistre, String titre, LocalDate echeance, String motif, String question) {
		if (titre == null || titre.isBlank() || titre.length() > 120) {
			throw new IllegalArgumentException("Le titre doit contenir entre 1 et 120 caractères.");
		}
		if (motif == null || motif.isBlank() || motif.length() > 500) {
			throw new IllegalArgumentException("Le motif doit contenir entre 1 et 500 caractères.");
		}
		if (echeance.isBefore(LocalDate.now())) {
			throw new IllegalArgumentException("L'échéance est déjà passée.");
		}
		String numero = numeroSinistre.strip().toUpperCase();
		gestion.consulterSinistre(numero); // échoue si le sinistre n'existe pas
		Proposition proposition = new Proposition(UUID.randomUUID(), numero, titre.strip(), echeance, motif.strip(),
				question, Statut.EN_ATTENTE, null, null);
		propositions.ajouter(proposition);
		return proposition;
	}

	public List<Proposition> lister() {
		return propositions.lister();
	}

	/** Seul endroit de l'application qui crée une tâche. */
	public Proposition approuver(UUID id) {
		Proposition proposition = trouver(id);
		reserver(id, List.of(Statut.EN_ATTENTE, Statut.EN_COURS), Statut.EN_COURS);
		try {
			// L'id sert de clé : réessayer après une coupure ne crée pas de deuxième tâche.
			gestion.creerTache(id.toString(), proposition.numeroSinistre(), proposition.titre(), proposition.echeance());
		}
		catch (DemandeRefuseeException e) {
			propositions.changerStatut(id, List.of(Statut.EN_COURS), Statut.EN_ATTENTE);
			throw e;
		}
		// Serveur injoignable : l'exception remonte et la proposition reste EN_COURS, à réessayer.
		propositions.changerStatut(id, List.of(Statut.EN_COURS), Statut.APPROUVEE);
		return trouver(id);
	}

	public Proposition refuser(UUID id) {
		trouver(id);
		reserver(id, List.of(Statut.EN_ATTENTE), Statut.REFUSEE);
		return trouver(id);
	}

	private void reserver(UUID id, List<Statut> attendus, Statut nouveau) {
		if (!propositions.changerStatut(id, attendus, nouveau)) {
			throw new DejaDecideeException();
		}
	}

	private Proposition trouver(UUID id) {
		return propositions.trouver(id).orElseThrow(PropositionInconnueException::new);
	}

	static class PropositionInconnueException extends RuntimeException {

		PropositionInconnueException() {
			super("Cette proposition n'existe pas.");
		}

	}

	static class DejaDecideeException extends RuntimeException {

		DejaDecideeException() {
			super("Une décision a déjà été prise pour cette proposition.");
		}

	}

}
