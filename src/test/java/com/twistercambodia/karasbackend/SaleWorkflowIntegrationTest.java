package com.twistercambodia.karasbackend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.jayway.jsonpath.JsonPath;
import com.twistercambodia.karasbackend.auth.dto.UserDto;
import com.twistercambodia.karasbackend.auth.entity.UserRole;
import com.twistercambodia.karasbackend.autoService.dto.AutoServiceDto;
import com.twistercambodia.karasbackend.config.TestSecurityConfig;
import com.twistercambodia.karasbackend.customer.dto.CustomerDto;
import com.twistercambodia.karasbackend.inventory.dto.CategoryDto;
import com.twistercambodia.karasbackend.inventory.dto.ProductRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.SubcategoryRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.UnitRequestDto;
import com.twistercambodia.karasbackend.maintenance.dto.MaintenanceAutoServiceDto;
import com.twistercambodia.karasbackend.maintenance.dto.MaintenanceDto;
import com.twistercambodia.karasbackend.sale.dto.ItemRequestDto;
import com.twistercambodia.karasbackend.sale.dto.SaleRequestDto;
import com.twistercambodia.karasbackend.sale.entity.PaymentType;
import com.twistercambodia.karasbackend.sale.entity.SaleStatus;
import com.twistercambodia.karasbackend.storage.config.MinioConfig;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import com.twistercambodia.karasbackend.vehicle.dto.VehicleDto;
import com.twistercambodia.karasbackend.vehicle.entity.VehicleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end sale behaviour: stock movements, maintenance services, payment, deletion and filters.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {KarasBackendApplication.class})
@WebAppConfiguration
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@TestPropertySource(locations="classpath:application.properties")
@ActiveProfiles("test")
public class SaleWorkflowIntegrationTest {
    private static final int START_QUANTITY = 100;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private MinioConfig minioConfig;

    @MockitoBean
    private StorageService storageService;

    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private String userId;

    private String customerId;

    private String vehicleId;

    private String oilUnitId;

    private String filterUnitId;

    private String tireServiceId;

    private String fluidServiceId;

    private String engineCategoryId;
    private String oilSubcategoryId;

    @BeforeEach
    public void setup() throws Exception {
        this.objectMapper = new ObjectMapper();
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.findAndRegisterModules();

        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(this.webApplicationContext)
                .apply(springSecurity())
                .build();

        UserDto userDto = new UserDto();
        userDto.setUsername("Cashier");
        userDto.setEmail("cashier@example.com");
        userDto.setRole(UserRole.ADMIN);
        this.userId = postJson("/users", userDto);

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("Engine");
        String categoryId = postMultipart("/categories", categoryDto);
        this.engineCategoryId = categoryId;

        SubcategoryRequestDto subcategoryRequestDto = new SubcategoryRequestDto();
        subcategoryRequestDto.setName("Oil and Filters");
        subcategoryRequestDto.setCategoryId(categoryId);
        String subcategoryId = postMultipart("/subcategories", subcategoryRequestDto);
        this.oilSubcategoryId = subcategoryId;

        this.oilUnitId = createUnit(createProduct("Engine Oil", subcategoryId), "1L", 500);
        this.filterUnitId = createUnit(createProduct("Oil Filter", subcategoryId), "Piece", 300);

        AutoServiceDto tireService = new AutoServiceDto();
        tireService.setName("Tire refill");
        tireService.setPrice(500);
        this.tireServiceId = postJson("/auto-services", tireService);

        AutoServiceDto fluidService = new AutoServiceDto();
        fluidService.setName("Fluid transfer");
        fluidService.setPrice(1000);
        this.fluidServiceId = postJson("/auto-services", fluidService);

        CustomerDto customerDto = new CustomerDto();
        customerDto.setName("Dara Sok");
        this.customerId = postJson("/customers", customerDto);
        customerDto.setId(customerId);

        this.vehicleId = createVehicle(customerDto, "Toyota Camry", "2A-1234");
    }

    @Test
    public void createSale_shouldDeductStockForEveryItem_status200() throws Exception {
        String saleId = createSale(saleRequest(item(oilUnitId, 3), item(filterUnitId, 1)));

        assertUnitQuantity(oilUnitId, START_QUANTITY - 3);
        assertUnitQuantity(filterUnitId, START_QUANTITY - 1);

        perform(get("/sales/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saleId))
                .andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    public void listUnits_popular_putsBestSellersFirst_status200() throws Exception {
        perform(get("/units?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(oilUnitId));

        createSale(saleRequest(item(filterUnitId, 1)));
        createSale(saleRequest(item(filterUnitId, 2)));

        perform(get("/units?page=0&size=10&sort=popular"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(filterUnitId))
                .andExpect(jsonPath("$.content[1].id").value(oilUnitId));
    }

    @Test
    public void createSale_withUnknownUnit_shouldRollBackSaleAndStock_status404() throws Exception {
        perform(
                post("/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                saleRequest(item(oilUnitId, 5), item("missing-unit", 1))
                        ))
        ).andExpect(status().isNotFound());

        assertUnitQuantity(oilUnitId, START_QUANTITY);

        perform(get("/sales?page=0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    public void updateSale_shouldRestockOldItemsBeforeDeductingNewOnes_status200() throws Exception {
        String saleId = createSale(saleRequest(item(oilUnitId, 10), item(filterUnitId, 2)));

        // drop the filter, lower the oil quantity
        perform(
                put("/sales/" + saleId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(saleRequest(item(oilUnitId, 4))))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(4));

        assertUnitQuantity(oilUnitId, START_QUANTITY - 4);
        assertUnitQuantity(filterUnitId, START_QUANTITY);
    }

    @Test
    public void deleteSale_shouldReturnStockAndMaintenance_status200() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 7));
        request.setMaintenance(maintenance(70000, service(tireServiceId, 500)));
        String saleId = createSale(request);

        assertUnitQuantity(oilUnitId, START_QUANTITY - 7);

        perform(delete("/sales/" + saleId))
                .andExpect(status().isOk());

        assertUnitQuantity(oilUnitId, START_QUANTITY);

        perform(get("/sales/" + saleId))
                .andExpect(status().isNotFound());
    }

    @Test
    public void restoreSale_shouldBringBackSameNumberAndTakeStockAgain_status200() throws Exception {
        String saleId = createSale(saleRequest(item(oilUnitId, 7)));
        perform(delete("/sales/" + saleId)).andExpect(status().isOk());
        assertUnitQuantity(oilUnitId, START_QUANTITY);

        perform(post("/sales/" + saleId + "/restore"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saleId))
                .andExpect(jsonPath("$.deletedAt").value(nullValue()));

        assertUnitQuantity(oilUnitId, START_QUANTITY - 7);
        perform(get("/sales/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));

        // a live sale can't be restored twice
        perform(post("/sales/" + saleId + "/restore")).andExpect(status().isNotFound());
    }

    @Test
    public void paySale_shouldMarkPaidWithoutChangingStock_status200() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 5));
        request.setStatus(SaleStatus.HOLD);
        String saleId = createSale(request);

        perform(put("/sales/pay/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(SaleStatus.PAID.toString()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        assertUnitQuantity(oilUnitId, START_QUANTITY - 5);

        // paying twice is a no-op
        perform(put("/sales/pay/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(SaleStatus.PAID.toString()));

        assertUnitQuantity(oilUnitId, START_QUANTITY - 5);
    }

    @Test
    public void createSale_withMaintenance_shouldPersistServices_status200() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 1));
        request.setMaintenance(maintenance(
                70000,
                service(tireServiceId, 500),
                service(fluidServiceId, 900)
        ));
        String saleId = createSale(request);

        // read back from the database, not the echo of the request
        perform(get("/sales/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance.mileage").value(70000))
                .andExpect(jsonPath("$.maintenance.vehicleId").value(vehicleId))
                .andExpect(jsonPath("$.maintenance.services", hasSize(2)))
                .andExpect(jsonPath("$.maintenance.services[*].service.id")
                        .value(containsInAnyOrder(tireServiceId, fluidServiceId)))
                .andExpect(jsonPath("$.maintenance.services[*].price")
                        .value(containsInAnyOrder(500, 900)));
    }

    @Test
    public void createSale_withMileage_newestReadingSetsVehicleKm_status200() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 1));
        request.setMileage(68000);
        String saleId = createSale(request);

        perform(get("/sales/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mileage").value(68000));
        perform(get("/vehicles/" + vehicleId))
                .andExpect(jsonPath("$.mileage").value(68000));

        // the newest sale's reading wins, even if lower (odometer swap, earlier typo);
        // the UI warns, the server records what the cashier typed
        SaleRequestDto lower = saleRequest(item(oilUnitId, 1));
        lower.setMileage(60000);
        String lowerId = createSale(lower);
        perform(get("/sales/" + lowerId)).andExpect(jsonPath("$.mileage").value(60000));
        perform(get("/vehicles/" + vehicleId)).andExpect(jsonPath("$.mileage").value(60000));

        // a sale without a reading leaves the km alone
        createSale(saleRequest(item(oilUnitId, 1)));
        perform(get("/vehicles/" + vehicleId)).andExpect(jsonPath("$.mileage").value(60000));
    }

    @Test
    public void mileageTypo_canBeCorrectedByEditingNewestSale_status200() throws Exception {
        SaleRequestDto first = saleRequest(item(oilUnitId, 1));
        first.setMileage(70000);
        createSale(first);

        SaleRequestDto typo = saleRequest(item(oilUnitId, 1));
        typo.setMileage(710000);
        String typoId = createSale(typo);
        perform(get("/vehicles/" + vehicleId)).andExpect(jsonPath("$.mileage").value(710000));

        typo.setMileage(71000);
        perform(put("/sales/" + typoId).contentType("application/json").content(objectMapper.writeValueAsString(typo)))
                .andExpect(status().isOk());
        perform(get("/vehicles/" + vehicleId)).andExpect(jsonPath("$.mileage").value(71000));
    }

    @Test
    public void createSale_holdWithDeposit_shouldKeepPaidAmount_status200() throws Exception {
        SaleRequestDto held = saleRequest(item(oilUnitId, 2));
        held.setStatus(SaleStatus.HOLD);
        held.setPaidAmount(2000);
        String heldId = createSale(held);
        perform(get("/sales/" + heldId)).andExpect(jsonPath("$.paidAmount").value(2000));

        // a paid sale never carries a partial amount
        SaleRequestDto paid = saleRequest(item(oilUnitId, 1));
        paid.setPaidAmount(500);
        String paidId = createSale(paid);
        perform(get("/sales/" + paidId)).andExpect(jsonPath("$.paidAmount").value(0));
    }

    @Test
    public void getCustomer_owedSumsHeldBalances_status200() throws Exception {
        // 2 x $1.00 oil + $5.00 labour = $7.00, $1.50 down -> owes $5.50
        SaleRequestDto withDeposit = saleRequest(item(oilUnitId, 2));
        withDeposit.setMaintenance(maintenance(70000, service(tireServiceId, 500)));
        withDeposit.setStatus(SaleStatus.HOLD);
        withDeposit.setPaidAmount(150);
        String depositId = createSale(withDeposit);

        // nothing down -> owes the whole $1.00
        SaleRequestDto nothingDown = saleRequest(item(filterUnitId, 1));
        nothingDown.setStatus(SaleStatus.HOLD);
        createSale(nothingDown);

        // paid sales and other customers' debts don't count
        createSale(saleRequest(item(oilUnitId, 5)));
        CustomerDto other = new CustomerDto();
        other.setName("Someone Else");
        String otherId = postJson("/customers", other);
        other.setId(otherId);
        SaleRequestDto theirs = saleRequest(item(oilUnitId, 9));
        theirs.setCustomerId(otherId);
        theirs.setVehicleId(createVehicle(other, "Honda Dream", "1B-0001"));
        theirs.setStatus(SaleStatus.HOLD);
        createSale(theirs);

        perform(get("/customers/" + customerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owed").value(650));

        perform(put("/sales/pay/" + depositId)).andExpect(status().isOk());
        perform(get("/customers/" + customerId)).andExpect(jsonPath("$.owed").value(100));

        // sales embed the customer without an owed figure
        perform(get("/sales/" + depositId)).andExpect(jsonPath("$.customer.owed").doesNotExist());
    }

    @Test
    public void createSale_withIssuedDate_keepsItAndRejectsFuture_status200() throws Exception {
        String issued = "2026-03-01T03:00:00Z";
        SaleRequestDto backdated = saleRequest(item(oilUnitId, 1));
        backdated.setCreatedAt(issued);
        String id = createSale(backdated);
        perform(get("/sales/" + id)).andExpect(jsonPath("$.createdAt").value(org.hamcrest.Matchers.startsWith("2026-03-01T03:00")));

        // editing without a date keeps the issued one
        SaleRequestDto edit = saleRequest(item(oilUnitId, 2));
        perform(put("/sales/" + id).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(edit)))
                .andExpect(status().isOk());
        perform(get("/sales/" + id)).andExpect(jsonPath("$.createdAt").value(org.hamcrest.Matchers.startsWith("2026-03-01T03:00")));

        SaleRequestDto future = saleRequest(item(oilUnitId, 1));
        future.setCreatedAt(Instant.now().plusSeconds(86400).toString());
        perform(post("/sales").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(future)))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void updateSale_removingLastService_dropsMaintenance_status200() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 1));
        request.setMaintenance(maintenance(70000, service(tireServiceId, 500)));
        String saleId = createSale(request);

        SaleRequestDto edit = saleRequest(item(oilUnitId, 1));
        perform(put("/sales/" + saleId).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(edit)))
                .andExpect(status().isOk());
        perform(get("/sales/" + saleId)).andExpect(jsonPath("$.maintenance").doesNotExist());
    }

    @Test
    public void createVehicle_manyWithoutPlate_status200() throws Exception {
        CustomerDto owner = new CustomerDto();
        owner.setId(customerId);
        createVehicle(owner, "Walk-in one", "-");
        createVehicle(owner, "Walk-in two", "");
        createVehicle(owner, "Walk-in three", " - ");
    }

    @Test
    public void createSale_sameRequestIdTwice_makesOneSale_status200() throws Exception {
        SaleRequestDto first = saleRequest(item(oilUnitId, 2));
        first.setRequestId("draft-123");
        String a = createSale(first);
        SaleRequestDto retry = saleRequest(item(oilUnitId, 2));
        retry.setRequestId("draft-123");
        String b = createSale(retry);
        org.junit.jupiter.api.Assertions.assertEquals(a, b);
        assertUnitQuantity(oilUnitId, START_QUANTITY - 2);
    }

    @Test
    public void createSale_fractionalCentPrice_isKept_status200() throws Exception {
        ItemRequestDto line = item(oilUnitId, 1);
        line.setPrice(637.5);
        String id = createSale(saleRequest(line));
        perform(get("/sales/" + id)).andExpect(jsonPath("$.items[0].price").value(637.5));
    }

    @Test
    public void createSale_negativeMileage_status400() throws Exception {
        SaleRequestDto request = saleRequest(item(oilUnitId, 1));
        request.setMileage(-1);
        perform(
                post("/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
        ).andExpect(status().isBadRequest());
    }

    @Test
    public void updateSale_addingMaintenanceToSaleWithoutOne_status200() throws Exception {
        String saleId = createSale(saleRequest(item(oilUnitId, 1)));

        SaleRequestDto update = saleRequest(item(oilUnitId, 1));
        update.setMaintenance(maintenance(71000, service(tireServiceId, 450)));

        perform(
                put("/sales/" + saleId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance.mileage").value(71000));

        perform(get("/sales/" + saleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance.services[*].service.id")
                        .value(contains(tireServiceId)));
    }

    @Test
    public void createSale_vehicleWithoutPlate_shouldAuditWithoutPlate_status200() throws Exception {
        CustomerDto customerDto = new CustomerDto();
        customerDto.setId(customerId);
        String noPlateVehicleId = createVehicle(customerDto, "Honda Dream", null);

        SaleRequestDto request = saleRequest(item(oilUnitId, 1));
        request.setVehicleId(noPlateVehicleId);
        createSale(request);
        createSale(saleRequest(item(oilUnitId, 1)));

        perform(get("/audits/audit-service/sale?page=0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].resourceName").value(containsInAnyOrder(
                        "Dara Sok - Honda Dream",
                        "Dara Sok - Toyota Camry (2A-1234)"
                )));
    }

    @Test
    public void getSales_shouldFilterByCreatedAtAndNewestFirst_status200() throws Exception {
        Instant before = Instant.now().minusSeconds(1);
        String first = createSale(saleRequest(item(oilUnitId, 1)));
        String second = createSale(saleRequest(item(oilUnitId, 1)));
        Instant after = Instant.now().plusSeconds(1);

        perform(get("/sales?page=0&createdAtFrom=" + before + "&createdAtTo=" + after))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(second, first)));

        perform(get("/sales?page=0&createdAtFrom=" + after))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        perform(get("/sales?page=0&createdAtTo=" + before))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    public void getSales_shouldCombineFilters_status200() throws Exception {
        SaleRequestDto held = saleRequest(item(oilUnitId, 1));
        held.setStatus(SaleStatus.HOLD);
        held.setPaymentType(PaymentType.CASH);
        String heldId = createSale(held);
        createSale(saleRequest(item(oilUnitId, 1)));

        perform(get("/sales?page=0&status=HOLD&paymentType=CASH&customerId=" + customerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(heldId)));

        perform(get("/sales?page=0&status=HOLD&paymentType=BANK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    public void getSales_searchByNamePlatePhoneAndInvoice_status200() throws Exception {
        CustomerDto other = new CustomerDto();
        other.setName("Denys Baraja");
        other.setContact("012 345 678");
        String otherId = postJson("/customers", other);
        other.setId(otherId);
        String otherVehicle = createVehicle(other, "Honda Dream", "PP-3585");

        String mine = createSale(saleRequest(item(oilUnitId, 1)));
        SaleRequestDto theirs = saleRequest(item(oilUnitId, 1));
        theirs.setCustomerId(otherId);
        theirs.setVehicleId(otherVehicle);
        String theirId = createSale(theirs);
        String digits = theirId.replaceAll("\\D", "").replaceFirst("^0+", "");

        String[] hitsTheirs = {
                "Denys Baraja", "denys", "baraja dream", "PP-3585", "pp3585", "3585",
                "012345678", "012-345", theirId, theirId.toLowerCase(), "gr" + digits
        };
        for (String q : hitsTheirs) {
            perform(get("/sales").param("page", "0").param("q", q))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].id").value(hasItem(theirId)))
                    .andExpect(jsonPath("$.content[*].id").value(not(hasItem(mine))));
        }

        perform(get("/sales").param("page", "0").param("q", "dara camry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(mine)));

        perform(get("/sales").param("page", "0").param("q", "denys camry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        perform(get("/sales").param("page", "0").param("q", "100%_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    public void getUnits_filterByCategoryAndSubcategory_status200() throws Exception {
        CategoryDto other = new CategoryDto();
        other.setName("Tires");
        String otherCategory = postMultipart("/categories", other);
        SubcategoryRequestDto sub = new SubcategoryRequestDto();
        sub.setName("Tubes");
        sub.setCategoryId(otherCategory);
        String otherSub = postMultipart("/subcategories", sub);
        String tubeUnit = createUnit(createProduct("Inner Tube", otherSub), "Piece", 250);

        perform(get("/units").param("page", "0").param("size", "50").param("categoryId", engineCategoryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(hasItems(oilUnitId, filterUnitId)))
                .andExpect(jsonPath("$.content[*].id").value(not(hasItem(tubeUnit))));

        perform(get("/units").param("page", "0").param("subcategoryId", otherSub))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(tubeUnit)));

        perform(get("/units").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    public void getSale_withUnknownId_status404() throws Exception {
        perform(get("/sales/GR-99999999"))
                .andExpect(status().isNotFound());
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        // audits reference the caller, so act as the created user once it exists
        String subject = userId == null ? "tester" : userId;
        return this.mockMvc.perform(request.with(TestSecurityConfig.testJwt(subject, "USER", "ADMIN")));
    }

    private String postJson(String url, Object body) throws Exception {
        String response = perform(
                post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body))
        )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private String postMultipart(String url, Object body) throws Exception {
        String json = objectMapper.writeValueAsString(body);
        MockMultipartFile data = new MockMultipartFile(
                "data",
                json,
                String.valueOf(MediaType.APPLICATION_JSON),
                json.getBytes()
        );
        String response = this.mockMvc.perform(
                multipart(url)
                        .file(data)
                        .with(TestSecurityConfig.testJwt(userId, "USER", "ADMIN"))
        )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private String createProduct(String name, String subcategoryId) throws Exception {
        ProductRequestDto productRequestDto = new ProductRequestDto();
        productRequestDto.setName(name);
        productRequestDto.setSubcategoryId(subcategoryId);
        productRequestDto.setVariable(false);
        return postMultipart("/products", productRequestDto);
    }

    private String createUnit(String productId, String name, int price) throws Exception {
        UnitRequestDto unitRequestDto = new UnitRequestDto();
        unitRequestDto.setName(name);
        unitRequestDto.setPrice(price);
        unitRequestDto.setQuantity(START_QUANTITY);
        unitRequestDto.setToBaseUnit(1);
        unitRequestDto.setProductId(productId);
        return postMultipart("/units", unitRequestDto);
    }

    private String createVehicle(CustomerDto customerDto, String makeAndModel, String plateNumber) throws Exception {
        VehicleDto vehicleDto = new VehicleDto();
        vehicleDto.setCustomer(customerDto);
        vehicleDto.setMakeAndModel(makeAndModel);
        vehicleDto.setPlateNumber(plateNumber);
        vehicleDto.setMileage(65000);
        vehicleDto.setVehicleType(VehicleType.PASSENGER_CAR);
        return postJson("/vehicles", vehicleDto);
    }

    private String createSale(SaleRequestDto saleRequestDto) throws Exception {
        return postJson("/sales", saleRequestDto);
    }

    private SaleRequestDto saleRequest(ItemRequestDto... items) {
        SaleRequestDto saleRequestDto = new SaleRequestDto();
        saleRequestDto.setUserId(userId);
        saleRequestDto.setCustomerId(customerId);
        saleRequestDto.setVehicleId(vehicleId);
        saleRequestDto.setDueAt(Instant.now().toString());
        saleRequestDto.setStatus(SaleStatus.PAID);
        saleRequestDto.setPaymentType(PaymentType.BANK);
        saleRequestDto.setItems(List.of(items));
        return saleRequestDto;
    }

    private ItemRequestDto item(String unitId, int quantity) {
        ItemRequestDto itemRequestDto = new ItemRequestDto();
        itemRequestDto.setUnitId(unitId);
        itemRequestDto.setQuantity(quantity);
        itemRequestDto.setPrice(100);
        return itemRequestDto;
    }

    private MaintenanceDto maintenance(int mileage, MaintenanceAutoServiceDto... services) {
        MaintenanceDto maintenanceDto = new MaintenanceDto();
        maintenanceDto.setCreatedAt(Instant.now().toString());
        maintenanceDto.setMileage(mileage);
        maintenanceDto.setVehicleId(vehicleId);
        maintenanceDto.setServices(new HashSet<>(Set.of(services)));
        return maintenanceDto;
    }

    private MaintenanceAutoServiceDto service(String autoServiceId, int price) {
        AutoServiceDto autoServiceDto = new AutoServiceDto();
        autoServiceDto.setId(autoServiceId);

        MaintenanceAutoServiceDto maintenanceAutoServiceDto = new MaintenanceAutoServiceDto();
        maintenanceAutoServiceDto.setService(autoServiceDto);
        maintenanceAutoServiceDto.setPrice(price);
        return maintenanceAutoServiceDto;
    }

    private void assertUnitQuantity(String unitId, int expected) throws Exception {
        perform(get("/units/" + unitId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(expected));
    }
}
