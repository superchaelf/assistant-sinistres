package fr.portfolio.gestion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class GestionRepository {

	record Contrat(String numero, String assure, String type, String formule, String statut) {
	}

	record Sinistre(String numero, String numeroContrat, String assure, String nature, LocalDate dateSinistre,
			BigDecimal montantEstime, String statut, String description) {
	}

	record Tache(long id, String numeroSinistre, String titre, LocalDate echeance) {
	}

	private final JdbcClient jdbc;

	GestionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<Contrat> rechercherContrats(String texte) {
		return jdbc.sql("""
				SELECT numero, assure, type, formule, statut FROM gestion.contrat
				WHERE upper(numero) = upper(:texte) OR position(lower(:texte) IN lower(assure)) > 0
				ORDER BY numero LIMIT 10""").param("texte", texte).query(Contrat.class).list();
	}

	Optional<Sinistre> trouverSinistre(String numero) {
		return jdbc.sql("""
				SELECT s.numero, s.numero_contrat, c.assure, s.nature, s.date_sinistre, s.montant_estime,
				       s.statut, s.description
				FROM gestion.sinistre s JOIN gestion.contrat c ON c.numero = s.numero_contrat
				WHERE s.numero = upper(:numero)""").param("numero", numero).query(Sinistre.class).optional();
	}

	Tache creerTache(String cle, String numeroSinistre, String titre, LocalDate echeance) {
		jdbc.sql("""
				INSERT INTO gestion.tache (cle_idempotence, numero_sinistre, titre, echeance)
				VALUES (:cle, :numero, :titre, :echeance)
				ON CONFLICT DO NOTHING""")
			.param("cle", cle)
			.param("numero", numeroSinistre)
			.param("titre", titre)
			.param("echeance", echeance)
			.update();
		return jdbc.sql("SELECT id, numero_sinistre, titre, echeance FROM gestion.tache WHERE cle_idempotence = :cle")
			.param("cle", cle)
			.query(Tache.class)
			.single();
	}

}
