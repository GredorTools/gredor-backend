package se.gredor.backend.rest.v1.resources

import io.smallrye.common.annotation.RunOnVirtualThread
import jakarta.inject.Inject
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.ws.rs.*
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.core.Response.Status
import org.jboss.logging.Logger
import org.jboss.resteasy.reactive.ClientWebApplicationException
import org.jboss.resteasy.reactive.server.ServerExceptionMapper
import org.openapi.quarkus.lamnaInArsredovisning_2_1_yaml.model.InlamningOK
import org.openapi.quarkus.lamnaInArsredovisning_2_1_yaml.model.KontrolleraSvar
import se.gredor.backend.auth.AuthConsts.PERSONAL_NUMBER_COOKIE_NAME
import se.gredor.backend.auth.AuthenticationRequired
import se.gredor.backend.bolagsverket.BolagsverketPreparationResponse
import se.gredor.backend.bolagsverket.BolagsverketService
import se.gredor.backend.rest.v1.config.PerResourceString
import se.gredor.backend.rest.v1.filter.GredorRestResource
import se.gredor.backend.rest.v1.model.bolagsverket.BolagsverketPreparationRequest
import se.gredor.backend.rest.v1.model.bolagsverket.BolagsverketSubmissionRequest
import se.gredor.backend.rest.v1.model.bolagsverket.BolagsverketValidationRequest
import se.gredor.backend.rest.v1.util.createErrorResponse
import se.gredor.backend.rest.v1.util.handleBolagsverketWebApplicationException

@Path("/v1/submission-flow/")
@AuthenticationRequired
@GredorRestResource(PerResourceString.SUBMISSION_FLOW)
@RunOnVirtualThread
class SubmissionFlowResource {

    @Inject
    internal lateinit var logger: Logger

    @Inject
    private lateinit var bolagsverketService: BolagsverketService

    /**
     * Hämtar Bolagsverkets avtalstext.
     */
    @POST
    @Path("prepare")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    fun prepare(
        @Valid preparationRequest: BolagsverketPreparationRequest,
        @NotNull @CookieParam(PERSONAL_NUMBER_COOKIE_NAME) personalNumber: String
    ): BolagsverketPreparationResponse {
        return bolagsverketService.prepareSubmission(
            personalNumber,
            preparationRequest.foretagOrgnr
        )
    }

    /**
     * Validerar en årsredovisning (iXBRL-fil) mot Bolagsverkets
     * valideringsregler.
     */
    @POST
    @Path("validate")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    fun validate(
        @Valid validationRequest: BolagsverketValidationRequest,
        @NotNull @CookieParam(PERSONAL_NUMBER_COOKIE_NAME) personalNumber: String
    ): KontrolleraSvar {
        return bolagsverketService.validateSubmission(
            personalNumber,
            validationRequest.foretagOrgnr,
            validationRequest.ixbrl
        )
    }

    /**
     * Lämnar in en årsredovisning (iXBRL-fil) till Bolagsverket. Aviseringar
     * skickas av Bolagsverket till den angivna e-postadressen.
     */
    @POST
    @Path("submit")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    fun submit(
        @Valid submissionRequest: BolagsverketSubmissionRequest,
        @NotNull @CookieParam(PERSONAL_NUMBER_COOKIE_NAME) personalNumber: String
    ): InlamningOK {
        val aviseringEpostList: MutableList<String> = mutableListOf()
        if (submissionRequest.aviseringEpostList != null) {
            aviseringEpostList += submissionRequest.aviseringEpostList
        }
        if (submissionRequest.aviseringEpost != null) {
            aviseringEpostList += submissionRequest.aviseringEpost
        }

        if (aviseringEpostList.isEmpty()) {
            throw BadRequestException(
                createErrorResponse(Status.BAD_REQUEST, "E-postadress för avisering saknas i anrop.")
            )
        }

        return bolagsverketService.submitSubmission(
            personalNumber,
            submissionRequest.signerPnr ?: personalNumber,
            submissionRequest.foretagOrgnr,
            submissionRequest.ixbrl,
            aviseringEpostList
        )
    }

    @ServerExceptionMapper
    fun handleClientWebApplicationException(exception: ClientWebApplicationException): Response {
        return handleBolagsverketWebApplicationException(exception, logger)
    }
}
