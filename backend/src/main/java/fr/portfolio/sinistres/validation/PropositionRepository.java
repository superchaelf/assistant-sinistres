package fr.portfolio.sinistres.validation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import fr.portfolio.sinistres.validation.Proposition.Statut;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PropositionRepository {

	private final JdbcClient jdbc;

	PropositionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	void ajouter(Proposition p) {
		jdbc.sql("""
				INSERT INTO proposition (id, numero_sinistre, titre, echeance, motif, question, statut)
				VALUES (:id, :numero, :titre, :echeance, :motif, :question, :statut)""")
			.param("id", p.id())
			.param("numero", p.numeroSinistre())
			.param("titre", p.titre())
			.param("echeance", p.echeance())
			.param("motif", p.motif())
			.param("question", p.question())
			.param("statut", p.statut().name())
			.update();
	}

	/** Celles à traiter d'abord, puis les plus récentes. */
	List<Proposition> lister() {
		return jdbc.sql("""
				SELECT * FROM proposition
				ORDER BY CASE WHEN statut IN ('EN_ATTENTE', 'EN_COURS') THEN 0 ELSE 1 END, creee_le DESC
				LIMIT 50""").query(Proposition.class).list();
	}

	Optional<Proposition> trouver(UUID id) {
		return jdbc.sql("SELECT * FROM proposition WHERE id = :id").param("id", id).query(Proposition.class).optional();
	}

	/**
	 * Change le statut seulement s'il vaut encore l'un des statuts attendus. La base tranche si deux
	 * personnes décident en même temps : une seule obtient « true ».
	 */
	boolean changerStatut(UUID id, List<Statut> attendus, Statut nouveau) {
		return jdbc.sql("""
				UPDATE proposition
				SET statut = :nouveau,
				    decidee_le = CASE WHEN :termine THEN now() ELSE NULL END
				WHERE id = :id AND statut IN (:attendus)""")
			.param("nouveau", nouveau.name())
			.param("termine", nouveau == Statut.APPROUVEE || nouveau == Statut.REFUSEE)
			.param("id", id)
			.param("attendus", attendus.stream().map(Enum::name).toList())
			.update() == 1;
	}

}
