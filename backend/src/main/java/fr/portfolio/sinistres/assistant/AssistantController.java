package fr.portfolio.sinistres.assistant;

import java.util.List;

import fr.portfolio.sinistres.recherche.RechercheDocumentaire;
import fr.portfolio.sinistres.recherche.Source;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/questions")
class AssistantController {

	static final String SANS_SOURCE = "Je n'ai trouvé aucun document qui permette de répondre à cette question.";

	private static final Logger log = LoggerFactory.getLogger(AssistantController.class);

	private final RechercheDocumentaire recherche;

	private final Redacteur redacteur;

	AssistantController(RechercheDocumentaire recherche, Redacteur redacteur) {
		this.recherche = recherche;
		this.redacteur = redacteur;
	}

	/** Flux d'événements : « sources », puis plusieurs « texte », puis « fin » (ou « erreur »). */
	@PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	Flux<ServerSentEvent<Object>> poser(@Valid @RequestBody Question question) {
		List<Source> sources = recherche.chercher(question.texte());
		// Pas de source : on n'appelle pas le LLM, il ne pourrait qu'inventer.
		Flux<String> reponse = sources.isEmpty() ? Flux.just(SANS_SOURCE)
				: redacteur.rediger(question.texte(), sources);

		return Flux.concat(Flux.just(evenement("sources", sources)),
				reponse.map(texte -> evenement("texte", new Morceau(texte))), Flux.just(evenement("fin", new Morceau(""))))
			.onErrorResume(erreur -> {
				log.error("Échec de la rédaction", erreur);
				return Flux.just(evenement("erreur", new Morceau("La rédaction de la réponse a échoué. Réessayez.")));
			});
	}

	private static ServerSentEvent<Object> evenement(String type, Object donnees) {
		return ServerSentEvent.builder(donnees).event(type).build();
	}

	record Question(@NotBlank @Size(max = 1000) String texte) {
	}

	record Morceau(String texte) {
	}

}
