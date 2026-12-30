package fr.portfolio.sinistres.documents;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Au démarrage, synchronise la base vectorielle avec les fichiers de resources/documents. */
@Component
public class IndexationDocuments implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(IndexationDocuments.class);

	private final ResourcePatternResolver ressources;

	private final DecoupeurMarkdown decoupeur;

	private final VectorStore vectorStore;

	private final JdbcTemplate jdbc;

	public IndexationDocuments(ResourcePatternResolver ressources, DecoupeurMarkdown decoupeur, VectorStore vectorStore,
			JdbcTemplate jdbc) {
		this.ressources = ressources;
		this.decoupeur = decoupeur;
		this.vectorStore = vectorStore;
		this.jdbc = jdbc;
	}

	@Override
	public void run(ApplicationArguments args) throws IOException {
		List<Document> passages = new ArrayList<>();
		for (Resource fichier : ressources.getResources("classpath:documents/*.md")) {
			passages.addAll(decoupeur.decouper(fichier.getFilename(), fichier.getContentAsString(StandardCharsets.UTF_8)));
		}

		Set<String> dejaIndexes = new HashSet<>(jdbc.queryForList("SELECT id::text FROM vector_store", String.class));
		List<Document> nouveaux = passages.stream().filter(p -> !dejaIndexes.contains(p.getId())).toList();
		Set<String> obsoletes = new HashSet<>(dejaIndexes);
		passages.forEach(p -> obsoletes.remove(p.getId()));

		// On ajoute avant de supprimer : la base n'est jamais vide pendant une mise à jour.
		if (!nouveaux.isEmpty()) {
			vectorStore.add(nouveaux);
		}
		if (!obsoletes.isEmpty()) {
			vectorStore.delete(List.copyOf(obsoletes));
		}
		log.info("Indexation : {} passages, {} ajoutés, {} supprimés", passages.size(), nouveaux.size(), obsoletes.size());
	}

}
