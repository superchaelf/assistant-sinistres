package fr.portfolio.sinistres.assistant;

import java.util.List;

import fr.portfolio.sinistres.recherche.Source;
import reactor.core.publisher.Flux;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Sans clé API : affiche le meilleur passage tel quel, sans LLM. */
@Component
@Profile("!claude")
class RedacteurDemo implements Redacteur {

	@Override
	public Flux<String> rediger(String question, List<Source> sources) {
		return Flux.just("Mode démo (sans IA générative). Passage le plus proche :\n\n",
				sources.get(0).extrait() + " [1]");
	}

}
