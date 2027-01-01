package fr.portfolio.sinistres.validation;

import java.time.LocalDate;
import java.util.UUID;

import fr.portfolio.sinistres.gestion.ClientGestion.GestionIndisponibleException;
import fr.portfolio.sinistres.validation.PropositionService.DejaDecideeException;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PropositionController.class)
class PropositionControllerTest {

	private static final String APPROUVER = "/api/propositions/" + UUID.randomUUID() + "/approuver";

	@Autowired
	MockMvc mvc;

	@MockitoBean
	PropositionService service;

	@Test
	void traduitLesErreursEnCodesHttp() throws Exception {
		given(service.approuver(any())).willThrow(new DejaDecideeException())
			.willThrow(new GestionIndisponibleException(new RuntimeException()));

		mvc.perform(post(APPROUVER).contentType(MediaType.APPLICATION_JSON)).andExpect(status().isConflict());
		mvc.perform(post(APPROUVER).contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadGateway());
	}

	@Test
	void enregistreUneDemandeSansLApprouver() throws Exception {
		mvc.perform(post("/api/propositions").contentType(MediaType.APPLICATION_JSON).content("""
				{"numeroSinistre":"SIN-2001","titre":"Relancer","echeance":"2027-01-15","motif":"Pièces","question":"Analyse"}"""))
			.andExpect(status().isCreated());

		verify(service).proposer("SIN-2001", "Relancer", LocalDate.of(2027, 1, 15), "Pièces", "Analyse");
		verify(service, never()).approuver(any());
	}

	@Test
	void refuseUneDemandeIncomplete() throws Exception {
		mvc.perform(post("/api/propositions").contentType(MediaType.APPLICATION_JSON).content("{\"titre\":\"Relancer\"}"))
			.andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}

	@Test
	void refuseUneRequeteQuUnAutreSitePourraitEnvoyer() throws Exception {
		mvc.perform(post(APPROUVER)).andExpect(status().isUnsupportedMediaType());
		mvc.perform(post(APPROUVER).contentType(MediaType.APPLICATION_FORM_URLENCODED))
			.andExpect(status().isUnsupportedMediaType());
		verifyNoInteractions(service);
	}

}
