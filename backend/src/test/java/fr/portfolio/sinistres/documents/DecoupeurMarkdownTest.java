package fr.portfolio.sinistres.documents;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.ai.document.Document;

import static org.assertj.core.api.Assertions.assertThat;

class DecoupeurMarkdownTest {

	private final DecoupeurMarkdown decoupeur = new DecoupeurMarkdown();

	@Test
	void creeUnPassageParSection() {
		List<Document> passages = decoupeur.decouper("vol.md", """
				# Contrat vol
				> Note ignorée

				## Franchise
				300 euros.

				## Délai
				48 heures.
				""");

		assertThat(passages).extracting(Document::getText)
			.containsExactly("Contrat vol - Franchise\n300 euros.", "Contrat vol - Délai\n48 heures.");
		assertThat(passages.get(1).getMetadata()).containsEntry("titre", "Contrat vol").containsEntry("section", "Délai");
	}

	@Test
	void changeIdentifiantSeulementSiLeTexteChange() {
		String id = decoupeur.decouper("a.md", "# T\n## S\ntexte").get(0).getId();

		assertThat(decoupeur.decouper("a.md", "# T\n## S\ntexte").get(0).getId()).isEqualTo(id);
		assertThat(decoupeur.decouper("a.md", "# T\n## S\nautre texte").get(0).getId()).isNotEqualTo(id);
	}

}
