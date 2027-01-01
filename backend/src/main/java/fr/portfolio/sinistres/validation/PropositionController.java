package fr.portfolio.sinistres.validation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import fr.portfolio.sinistres.gestion.ClientGestion.DemandeRefuseeException;
import fr.portfolio.sinistres.gestion.ClientGestion.GestionIndisponibleException;
import fr.portfolio.sinistres.validation.PropositionService.DejaDecideeException;
import fr.portfolio.sinistres.validation.PropositionService.PropositionInconnueException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/propositions")
class PropositionController {

	private final PropositionService service;

	PropositionController(PropositionService service) {
		this.service = service;
	}

	@GetMapping
	List<Proposition> lister() {
		return service.lister();
	}

	/** Enregistre une demande en attente. Aucune tâche n'est créée ici. */
	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	Proposition proposer(@Valid @RequestBody Demande demande) {
		return service.proposer(demande.numeroSinistre(), demande.titre(), demande.echeance(), demande.motif(),
				demande.question());
	}

	// Exiger du JSON empêche un autre site web d'approuver à l'insu de l'utilisateur :
	// le navigateur demande alors une autorisation (CORS) que ce serveur n'accorde pas.
	@PostMapping(path = "/{id}/approuver", consumes = MediaType.APPLICATION_JSON_VALUE)
	Proposition approuver(@PathVariable UUID id) {
		return service.approuver(id);
	}

	@PostMapping(path = "/{id}/refuser", consumes = MediaType.APPLICATION_JSON_VALUE)
	Proposition refuser(@PathVariable UUID id) {
		return service.refuser(id);
	}

	record Demande(@NotBlank String numeroSinistre, @NotBlank String titre, @NotNull LocalDate echeance,
			@NotBlank String motif, @NotBlank @Size(max = 1000) String question) {
	}

	@ExceptionHandler
	ProblemDetail invalide(IllegalArgumentException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail inconnue(PropositionInconnueException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail dejaDecidee(DejaDecideeException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail refusee(DemandeRefuseeException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, "Le système de gestion a refusé la demande. Vérifiez le numéro du sinistre.");
	}

	@ExceptionHandler
	ProblemDetail indisponible(GestionIndisponibleException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
				"Le serveur de gestion ne répond pas. Réessayez : la tâche ne sera pas créée en double.");
	}

}
