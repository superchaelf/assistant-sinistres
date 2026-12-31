package fr.portfolio.sinistres.assistant;

import java.util.List;

import fr.portfolio.sinistres.recherche.Source;
import reactor.core.publisher.Flux;

/** Le « G » de RAG : rédige une réponse à partir des sources, morceau par morceau. */
public interface Redacteur {

	String SANS_SOURCE = "Je n'ai trouvé aucun document qui permette de répondre à cette question.";

	/** La liste de sources peut être vide : la question porte peut-être sur un dossier. */
	Flux<String> rediger(String question, List<Source> sources);

}
