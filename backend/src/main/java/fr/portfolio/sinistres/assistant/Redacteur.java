package fr.portfolio.sinistres.assistant;

import java.util.List;

import fr.portfolio.sinistres.recherche.Source;
import reactor.core.publisher.Flux;

/** Le « G » de RAG : rédige une réponse à partir des sources, morceau par morceau. */
public interface Redacteur {

	Flux<String> rediger(String question, List<Source> sources);

}
