package fr.portfolio.sinistres.validation;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import fr.portfolio.sinistres.gestion.ClientGestion;
import fr.portfolio.sinistres.gestion.ClientGestion.DemandeRefuseeException;
import fr.portfolio.sinistres.gestion.ClientGestion.GestionIndisponibleException;
import fr.portfolio.sinistres.validation.Proposition.Statut;
import fr.portfolio.sinistres.validation.PropositionService.DejaDecideeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class PropositionServiceTest {

	private static final UUID ID = UUID.randomUUID();

	private static final LocalDate DEMAIN = LocalDate.now().plusDays(1);

	private final PropositionRepository propositions = mock();

	private final ClientGestion gestion = mock();

	private final PropositionService service = new PropositionService(propositions, gestion);

	@BeforeEach
	void preparer() {
		given(propositions.trouver(ID)).willReturn(Optional
			.of(new Proposition(ID, "SIN-2001", "Relancer", DEMAIN, "Motif", "Question", Statut.EN_ATTENTE, null, null)));
	}

	@Test
	void proposerNeCreeAucuneTache() {
		service.proposer("sin-2001", "Relancer", DEMAIN, "Motif", "Question");

		verify(propositions).ajouter(any());
		verify(gestion, never()).creerTache(any(), any(), any(), any());
	}

	@Test
	void refuseUnePropositionSurUnSinistreInconnu() {
		given(gestion.consulterSinistre("SIN-9")).willThrow(new DemandeRefuseeException("inconnu"));

		assertThatThrownBy(() -> service.proposer("SIN-9", "Relancer", DEMAIN, "Motif", "Question"))
			.isInstanceOf(DemandeRefuseeException.class);
		verify(propositions, never()).ajouter(any());
	}

	@Test
	void approuverCreeLaTacheAvecLIdCommeCle() {
		accepter(List.of(Statut.EN_ATTENTE, Statut.EN_COURS), Statut.EN_COURS);

		service.approuver(ID);

		verify(gestion).creerTache(ID.toString(), "SIN-2001", "Relancer", DEMAIN);
		verify(propositions).changerStatut(ID, List.of(Statut.EN_COURS), Statut.APPROUVEE);
	}

	@Test
	void neCreeRienSiUneDecisionExisteDeja() {
		assertThatThrownBy(() -> service.approuver(ID)).isInstanceOf(DejaDecideeException.class);
		verify(gestion, never()).creerTache(any(), any(), any(), any());
	}

	@Test
	void resteAReessayerSiLeServeurNeRepondPas() {
		accepter(List.of(Statut.EN_ATTENTE, Statut.EN_COURS), Statut.EN_COURS);
		given(gestion.creerTache(any(), any(), any(), any()))
			.willThrow(new GestionIndisponibleException(new RuntimeException()));

		assertThatThrownBy(() -> service.approuver(ID)).isInstanceOf(GestionIndisponibleException.class);
		verify(propositions, never()).changerStatut(ID, List.of(Statut.EN_COURS), Statut.APPROUVEE);
		verify(propositions, never()).changerStatut(ID, List.of(Statut.EN_COURS), Statut.EN_ATTENTE);
	}

	private void accepter(List<Statut> attendus, Statut nouveau) {
		given(propositions.changerStatut(ID, attendus, nouveau)).willReturn(true);
	}

}
