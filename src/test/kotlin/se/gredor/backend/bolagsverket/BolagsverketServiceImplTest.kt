package se.gredor.backend.bolagsverket

import io.mockk.every
import io.quarkiverse.test.junit.mockk.InjectMock
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.eclipse.microprofile.rest.client.inject.RestClient
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.openapi.quarkus.hamtaArsredovisningsinformation_1_4_yaml.api.InformationApi
import org.openapi.quarkus.hamtaArsredovisningsinformation_1_4_yaml.model.Foretradare
import org.openapi.quarkus.hamtaArsredovisningsinformation_1_4_yaml.model.Funktion
import org.openapi.quarkus.hamtaArsredovisningsinformation_1_4_yaml.model.Grunduppgifter
import org.openapi.quarkus.hamtaArsredovisningsinformation_1_4_yaml.model.Rakenskapsperiod
import org.openapi.quarkus.lamnaInArsredovisning_2_1_yaml.api.InlamningApi
import org.openapi.quarkus.lamnaInArsredovisning_2_1_yaml.api.KontrollApi
import org.openapi.quarkus.lamnaInArsredovisning_2_1_yaml.model.*
import java.time.LocalDate
import java.util.*

@QuarkusTest
class BolagsverketServiceImplTest {

    private val mockOrgnr = "5569999999"
    private val mockOrgnamn = "Testbolaget AB"
    private val mockSubmitterPnr = "198605082380"
    private val mockSignerPnr = "195611012765"
    private val mockEmails = listOf("test1@example.com", "test2@example.com")

    @Inject
    lateinit var bolagsverketService: BolagsverketService

    @InjectMock(convertScopes = true)
    @RestClient
    lateinit var informationApi: InformationApi

    @InjectMock(convertScopes = true)
    @RestClient
    lateinit var inlamningApi: InlamningApi

    @InjectMock(convertScopes = true)
    @RestClient
    lateinit var kontrollApi: KontrollApi

    @BeforeEach
    fun setup() {
        assertInstanceOf(BolagsverketServiceImpl::class.java, bolagsverketService)
    }

    @Test
    fun getRecords_returnsDataFromApi_givenNoVDOrLikvidator() {
        val periods = listOf(
            Rakenskapsperiod().from(LocalDate.of(2024, 1, 1)).tom(LocalDate.of(2024, 12, 31)),
        )

        // Mocka
        every { informationApi.grunduppgifter(any(), mockOrgnr) } returns Grunduppgifter()
            .namn(mockOrgnamn)
            .rakenskapsperioder(periods)
            .foretradare(
                listOf(
                    Foretradare().fornamn("Test").namn("Testsson").personnummer(mockSubmitterPnr).funktioner(
                        listOf(
                            Funktion().kod("LE").text("styrelseledamot"),
                        )
                    ),
                    Foretradare().fornamn("Annan").namn("Annansson").annanIdentitet("1234567890").funktioner(
                        listOf(
                            Funktion().kod("SU").text("styrelsesuppleant"),
                        )
                    )
                )
            )

        // Kör och verifiera
        val resp = bolagsverketService.getRecords(mockOrgnr)

        assertEquals(mockOrgnamn, resp.foretagsnamn)
        assertEquals(periods, resp.rakenskapsperioder)
        assertFalse(resp.harVerkstallandeDirektor)
        assertFalse(resp.harLikvidator)
    }

    @Test
    fun getRecords_returnsDataFromApi_givenHasVD() {
        val periods = listOf(
            Rakenskapsperiod().from(LocalDate.of(2023, 1, 1)).tom(LocalDate.of(2023, 12, 31)),
            Rakenskapsperiod().from(LocalDate.of(2024, 1, 1)).tom(LocalDate.of(2024, 12, 31)),
        )

        // Mocka
        every { informationApi.grunduppgifter(any(), mockOrgnr) } returns Grunduppgifter()
            .namn(mockOrgnamn)
            .rakenskapsperioder(periods)
            .foretradare(
                listOf(
                    Foretradare().fornamn("Test").namn("Testsson").personnummer(mockSubmitterPnr).funktioner(
                        listOf(
                            Funktion().kod("LE").text("styrelseledamot"),
                            Funktion().kod("VD").text("verkställande direktör")
                        )
                    ),
                    Foretradare().fornamn("Annan").namn("Annansson").annanIdentitet("1234567890").funktioner(
                        listOf(
                            Funktion().kod("SU").text("styrelsesuppleant")
                        )
                    )
                )
            )

        // Kör och verifiera
        val resp = bolagsverketService.getRecords(mockOrgnr)

        assertEquals(mockOrgnamn, resp.foretagsnamn)
        assertEquals(periods, resp.rakenskapsperioder)
        assertTrue(resp.harVerkstallandeDirektor)
        assertFalse(resp.harLikvidator)
    }

    @Test
    fun getRecords_returnsDataFromApi_givenHasLikvidator() {
        val periods = listOf(
            Rakenskapsperiod().from(LocalDate.of(2021, 1, 1)).tom(LocalDate.of(2021, 12, 31)),
            Rakenskapsperiod().from(LocalDate.of(2022, 1, 1)).tom(LocalDate.of(2022, 12, 31)),
            Rakenskapsperiod().from(LocalDate.of(2023, 1, 1)).tom(LocalDate.of(2023, 12, 31)),
            Rakenskapsperiod().from(LocalDate.of(2024, 1, 1)).tom(LocalDate.of(2024, 12, 31)),
        )

        // Mocka
        every { informationApi.grunduppgifter(any(), mockOrgnr) } returns Grunduppgifter()
            .namn(mockOrgnamn)
            .rakenskapsperioder(periods)
            .foretradare(
                listOf(
                    Foretradare().fornamn("Ludvig").namn("Likvidator").personnummer(mockSubmitterPnr).funktioner(
                        listOf(
                            Funktion().kod("LI").text("likvidator")
                        )
                    )
                )
            )

        // Kör och verifiera
        val resp = bolagsverketService.getRecords(mockOrgnr)

        assertEquals(mockOrgnamn, resp.foretagsnamn)
        assertEquals(periods, resp.rakenskapsperioder)
        assertFalse(resp.harVerkstallandeDirektor)
        assertTrue(resp.harLikvidator)
    }

    @Test
    fun prepareSubmission_returnsDataFromApi() {
        val avtalstextAndrad = LocalDate.now()

        // Mocka
        every { inlamningApi.skapaInlamningtoken(any(), any()) } returns SkapaTokenOK()
            .token(UUID.randomUUID())
            .avtalstext("Text")
            .avtalstextAndrad(avtalstextAndrad)

        // Kör och verifiera
        val resp = bolagsverketService.prepareSubmission(mockSubmitterPnr, mockOrgnr)
        assertEquals("Text", resp.avtalstext)
        assertEquals(avtalstextAndrad, resp.avtalstextAndrad)
    }

    @Test
    fun validateSubmission_returnsDataFromApi() {
        val token = UUID.randomUUID()

        // Mocka
        every { inlamningApi.skapaInlamningtoken(any(), any()) } returns SkapaTokenOK().token(token)

        every { kontrollApi.kontrollera(any(), token, any()) } returns KontrolleraSvar().orgnr(mockOrgnr).utfall(
            listOf(
                KontrolleraUtfall().kod("1337").text("Fel 1"),
                KontrolleraUtfall().kod("1338").text("Fel 2")
            )
        )

        // Kör och verifiera
        val resp = bolagsverketService.validateSubmission(mockSubmitterPnr, mockOrgnr, getIxbrl())
        assertEquals(mockOrgnr, resp.orgnr)
        assertEquals(2, resp.utfall.size)
        assertEquals("1337", resp.utfall.get(0).kod)
        assertEquals("Fel 1", resp.utfall.get(0).text)
        assertEquals("1338", resp.utfall.get(1).kod)
        assertEquals("Fel 2", resp.utfall.get(1).text)
    }

    @Test
    fun submitSubmission_returnsDataFromApi() {
        val token = UUID.randomUUID()

        // Mocka
        every { inlamningApi.skapaInlamningtoken(any(), any()) } returns SkapaTokenOK().token(token)

        every {
            inlamningApi.inlamning(
                any(),
                token,
                any()
            )
        } returns InlamningOK()
            .orgnr(mockOrgnr)
            .avsandare(mockSubmitterPnr)
            .undertecknare(mockSignerPnr)
            .url("https://example.com")
            .handlingsinfo(
                Handlingsinfo().idnummer("ABC123").dokumentlangd(123).sha256checksumma(ByteArray(32))
            )

        // Kör och verifiera
        val resp =
            bolagsverketService.submitSubmission(mockSubmitterPnr, mockSignerPnr, mockOrgnr, getIxbrl(), mockEmails)
        assertEquals(mockOrgnr, resp.orgnr)
        assertEquals(mockSubmitterPnr, resp.avsandare)
        assertEquals(mockSignerPnr, resp.undertecknare)
        assertEquals("https://example.com", resp.url)
        assertEquals("ABC123", resp.handlingsinfo?.idnummer)
        assertEquals(123, resp.handlingsinfo?.dokumentlangd)
        assertEquals(32, resp.handlingsinfo?.sha256checksumma?.size)
    }

    fun getIxbrl(): ByteArray =
        Base64.getEncoder().encode(
            this::class.java.getResourceAsStream("/testfil.xhtml")?.bufferedReader()?.readText()
                ?.toByteArray() ?: throw RuntimeException("Could not read test file")
        )
}
