package fr.portfolio.sinistres.assistant;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fr.portfolio.sinistres.gestion.ClientGestion;
import fr.portfolio.sinistres.gestion.ClientGestion.DemandeRefuseeException;
import fr.portfolio.sinistres.gestion.ClientGestion.GestionIndisponibleException;
import fr.portfolio.sinistres.recherche.Source;
import fr.portfolio.sinistres.validation.PropositionService;
import reactor.core.publisher.Flux;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Sans clé API : des règles simples remplacent le LLM, pour essayer toute l'application gratuitement. */
@Component
@Profile("!claude")
class RedacteurDemo implements Redacteur {

	private static final Pattern SINISTRE = Pattern.compile("SIN-\\d+", Pattern.CASE_INSENSITIVE);

	private static final Pattern TACHE = Pattern.compile("tâche|tache|rappel|relance",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private final ClientGestion gestion;

	private final PropositionService propositions;

	RedacteurDemo(ClientGestion gestion, PropositionService propositions) {
		this.gestion = gestion;
		this.propositions = propositions;
	}

	@Override
	public Flux<String> rediger(String question, List<Source> sources) {
		return Flux.defer(() -> Flux.just("Mode démo (sans IA générative).\n\n", repondre(question, sources)));
	}

	private String repondre(String question, List<Source> sources) {
		Matcher sinistre = SINISTRE.matcher(question);
		if (sinistre.find()) {
			try {
				return repondreSurSinistre(question, sinistre.group().toUpperCase());
			}
			catch (DemandeRefuseeException e) {
				return "Je n'ai pas trouvé ce sinistre.";
			}
			catch (GestionIndisponibleException e) {
				return "Le serveur de gestion ne répond pas : je ne peux pas consulter ce dossier.";
			}
		}
		return sources.isEmpty() ? SANS_SOURCE : "Passage le plus proche :\n" + sources.get(0).extrait() + " [1]";
	}

	private String repondreSurSinistre(String question, String numero) {
		if (TACHE.matcher(question).find()) {
			propositions.proposer(numero, "Relancer l'assuré", LocalDate.now().plusDays(7),
					"Demande faite dans l'assistant.", question);
			return "J'ai proposé une tâche pour " + numero
					+ ". Elle sera créée seulement si vous l'approuvez dans l'onglet « À valider ».";
		}
		return "Réponse de l'outil MCP consulterSinistre :\n" + gestion.consulterSinistre(numero);
	}

}
