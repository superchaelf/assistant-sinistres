package fr.portfolio.sinistres.recherche;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Le « R » de RAG : retrouve les passages dont le sens est le plus proche de la question. */
@Service
public class RechercheDocumentaire {

	private final VectorStore vectorStore;

	private final int nombrePassages;

	private final double scoreMinimum;

	public RechercheDocumentaire(VectorStore vectorStore,
			@Value("${sinistres.recherche.nombre-passages}") int nombrePassages,
			@Value("${sinistres.recherche.score-minimum}") double scoreMinimum) {
		this.vectorStore = vectorStore;
		this.nombrePassages = nombrePassages;
		this.scoreMinimum = scoreMinimum;
	}

	public List<Source> chercher(String question) {
		List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
			.query(question)
			.topK(nombrePassages)
			.similarityThreshold(scoreMinimum)
			.build());
		List<Source> sources = new ArrayList<>();
		for (Document document : documents) {
			String texte = document.getText();
			sources.add(new Source(sources.size() + 1, (String) document.getMetadata().get("titre"),
					(String) document.getMetadata().get("section"), texte.substring(texte.indexOf('\n') + 1),
					document.getScore()));
		}
		return sources;
	}

}
