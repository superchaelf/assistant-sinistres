package fr.portfolio.sinistres.documents;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

/**
 * Découpe un document Markdown en passages : un passage par section « ## ».
 * Découper par section garde chaque règle entière, et permet de citer une section précise.
 */
@Component
public class DecoupeurMarkdown {

	public List<Document> decouper(String fichier, String markdown) {
		String titre = fichier;
		String section = null;
		StringBuilder texte = new StringBuilder();
		List<Document> passages = new ArrayList<>();

		for (String ligne : markdown.lines().toList()) {
			if (ligne.startsWith("# ")) {
				titre = ligne.substring(2).strip();
			}
			else if (ligne.startsWith("## ")) {
				ajouter(passages, fichier, titre, section, texte);
				section = ligne.substring(3).strip();
				texte.setLength(0);
			}
			else {
				texte.append(ligne).append('\n');
			}
		}
		ajouter(passages, fichier, titre, section, texte);
		return passages;
	}

	private void ajouter(List<Document> passages, String fichier, String titre, String section, StringBuilder texte) {
		if (section == null || texte.toString().isBlank()) {
			return;
		}
		// Le titre et la section donnent du contexte au passage, donc un meilleur embedding.
		String contenu = titre + " - " + section + "\n" + texte.toString().strip();
		// Identifiant calculé depuis le contenu : même texte, même id. Un passage modifié change d'id.
		String id = UUID.nameUUIDFromBytes((fichier + "|" + contenu).getBytes(StandardCharsets.UTF_8)).toString();
		passages.add(new Document(id, contenu, Map.of("fichier", fichier, "titre", titre, "section", section)));
	}

}
