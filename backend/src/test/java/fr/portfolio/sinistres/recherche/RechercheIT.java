package fr.portfolio.sinistres.recherche;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Évalue la recherche avec la vraie base et le vrai modèle : SINISTRES_IT=true ./mvnw test -Dtest=RechercheIT
 * À relancer après tout changement de découpage, de modèle ou de seuil.
 */
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "SINISTRES_IT", matches = "true")
class RechercheIT {

	/** Question, puis section attendue. */
	private static final String[] CAS = {
				"Mon client a oublié ses clés sur le contact et sa voiture a disparu", "Clés laissées dans le véhicule",
				"Quelle est la franchise pour une fuite d'eau ?", "Franchise et plafonds",
				"Combien de temps a l'assuré pour porter plainte après un cambriolage ?", "Conditions de garantie",
				"Un impact sur le pare-brise, combien reste à la charge du client ?", "Franchise bris de glace",
				"À partir de quel montant faut-il envoyer un expert sur place ?", "Seuils d'expertise",
				"Puis-je valider seul un paiement de 8 000 euros ?", "Validation des montants",
				"L'appartement a brûlé, où la famille peut-elle dormir ?", "Relogement d'urgence",
				"La facture me semble falsifiée, que dois-je faire ?", "Conduite à tenir en cas de fraude",
				"Le jeune conducteur n'était pas déclaré au contrat", "Conducteur novice",
				"Quand l'argent sera-t-il versé après l'accord ?", "Délai de paiement",
				"Comment calcule-t-on la perte de valeur d'un ordinateur de 4 ans ?", "Vétusté",
				"Le client n'est pas d'accord avec le rapport de l'expert", "Contestation du rapport",
				"Le client a déclaré son sinistre trop tard", "Déclaration tardive",
				"Les bijoux volés sont-ils remboursés ?", "Objets de valeur",
				"Le lave-vaisselle a débordé, est-ce couvert ?", "Événements couverts" };

	@Autowired
	RechercheDocumentaire recherche;

	@Test
	void retrouveLaBonneSection() {
		int premiers = 0;
		List<String> absents = new ArrayList<>();
		for (int i = 0; i < CAS.length; i += 2) {
			List<String> sections = recherche.chercher(CAS[i]).stream().map(Source::section).toList();
			if (!sections.contains(CAS[i + 1])) {
				absents.add(CAS[i]);
			}
			else if (sections.indexOf(CAS[i + 1]) == 0) {
				premiers++;
			}
		}
		System.out.printf("Bonne section en 1re position : %d/%d, absente : %s%n", premiers, CAS.length / 2, absents);
		assertThat(premiers).isGreaterThanOrEqualTo(13);
		assertThat(absents).hasSizeLessThanOrEqualTo(1);
	}

	@Test
	void ecarteLesQuestionsHorsSujet() {
		assertThat(recherche.chercher("Quelle est la recette de la tarte aux pommes ?")).isEmpty();
		assertThat(recherche.chercher("Écris une fonction Python qui trie une liste")).isEmpty();
	}

}
