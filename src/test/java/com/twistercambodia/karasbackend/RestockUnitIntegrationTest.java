package com.twistercambodia.karasbackend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.jayway.jsonpath.JsonPath;
import com.twistercambodia.karasbackend.auth.dto.UserDto;
import com.twistercambodia.karasbackend.auth.entity.UserRole;
import com.twistercambodia.karasbackend.config.TestSecurityConfig;
import com.twistercambodia.karasbackend.inventory.dto.*;
import com.twistercambodia.karasbackend.inventory.enums.StockUpdate;
import com.twistercambodia.karasbackend.storage.config.MinioConfig;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {KarasBackendApplication.class})
@WebAppConfiguration
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@WithMockUser(username="admin", roles={"USER", "ADMIN"})
@TestPropertySource(properties = "server.port=0")
@TestPropertySource(locations="classpath:application.properties")
@ActiveProfiles("test")
public class RestockUnitIntegrationTest {
    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private MinioConfig minioConfig; // Mock the MinIO configuration bean.

    @MockitoBean
    private StorageService storageService; // Mock the StorageService.

    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    List<UnitRequestDto> unitRequestDtos = new ArrayList<>();

    SubcategoryRequestDto subcategoryRequestDto = new SubcategoryRequestDto();

    ProductRequestDto productRequestDto;

    UserDto userDto;


    public void setupProducts(ProductRequestDto requestProductRequestDto) throws Exception {
        String json = objectMapper.writeValueAsString(requestProductRequestDto);
        MockMultipartFile file = new MockMultipartFile(
                "data",
                json,
                String.valueOf(MediaType.APPLICATION_JSON),
                json.getBytes()
        );

        MvcResult mvcResult = this.mockMvc.perform(
                multipart("/products")
                        .file(file)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andReturn();

        String id = JsonPath.read(mvcResult.getResponse().getContentAsString(), "$.id");

        requestProductRequestDto.setId(id);

        productRequestDto = requestProductRequestDto;
    }

    public void setupObjectMapper() {
        this.objectMapper = new ObjectMapper();
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.findAndRegisterModules();
    }

    public void setupProductsWithUnits(List<UnitRequestDto> mockedUnitRequestDtos) throws Exception {
        for (UnitRequestDto unitRequestDto : mockedUnitRequestDtos) {
            unitRequestDto.setProductId(productRequestDto.getId());
            String json = objectMapper.writeValueAsString(unitRequestDto);

            MockMultipartFile file = new MockMultipartFile(
                    "data",
                    json,
                    String.valueOf(MediaType.APPLICATION_JSON),
                    json.getBytes()
            );

            MvcResult mvcResult = this.mockMvc.perform(
                            multipart("/units")
                                    .file(file)
                                    .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
                    )
                    .andReturn();

            String id = JsonPath.read(mvcResult.getResponse().getContentAsString(), "$.id");

            UnitRequestDto addedUnitRequestDto = new UnitRequestDto();

            addedUnitRequestDto.setId(id);
            addedUnitRequestDto.setName(unitRequestDto.getName());
            addedUnitRequestDto.setPrice(unitRequestDto.getPrice());
            addedUnitRequestDto.setProductId(unitRequestDto.getProductId());
            addedUnitRequestDto.setToBaseUnit(unitRequestDto.getToBaseUnit());
            addedUnitRequestDto.setQuantity(unitRequestDto.getQuantity());
            unitRequestDtos.add(addedUnitRequestDto);
        }
    }

    @BeforeEach
    public void setup() throws Exception {
        this.setupObjectMapper();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(this.webApplicationContext)
                .apply(springSecurity())
                .build();

        // Create User
        this.userDto = new UserDto();

        userDto.setUsername("Service Person A");
        userDto.setRole(UserRole.ADMIN);
        userDto.setEmail("admin@example.com");

        String json = objectMapper.writeValueAsString(userDto);

        MvcResult mvcResult = this.mockMvc.perform(
                        post("/users")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                                .with(TestSecurityConfig.testJwt("admin", "USER", "ADMIN"))
                )
                .andExpect(status().isOk())
                .andReturn();

        String id = JsonPath.read(mvcResult.getResponse().getContentAsString(), "$.id");

        userDto.setId(id);

        CategoryDto categoryDto = new CategoryDto();
        categoryDto.setName("Engine Oil");

        json = objectMapper.writeValueAsString(categoryDto);
        MockMultipartFile file = new MockMultipartFile(
                "data",
                json,
                String.valueOf(MediaType.APPLICATION_JSON),
                json.getBytes()
        );

        mvcResult = this.mockMvc.perform(
                multipart("/categories")
                        .file(file)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andReturn();

        id = JsonPath.read(mvcResult.getResponse().getContentAsString(), "$.id");

        categoryDto.setId(id);

        subcategoryRequestDto = new SubcategoryRequestDto();
        subcategoryRequestDto.setName("Passenger Engine Oil");
        subcategoryRequestDto.setCategoryId(categoryDto.getId());

        json = objectMapper.writeValueAsString(subcategoryRequestDto);
        file = new MockMultipartFile(
                "data",
                json,
                String.valueOf(MediaType.APPLICATION_JSON),
                json.getBytes()
        );

        mvcResult = this.mockMvc.perform(
                multipart("/subcategories")
                        .file(file)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andReturn();

        id = JsonPath.read(mvcResult.getResponse().getContentAsString(), "$.id");

        subcategoryRequestDto.setId(id);

        // create product
        productRequestDto = new ProductRequestDto();
        productRequestDto.setSubcategoryId(subcategoryRequestDto.getId());
        productRequestDto.setName("Engine Oil A");
        productRequestDto.setVariable(true);
        productRequestDto.setBaseUnit("1L");

        this.setupProducts(productRequestDto);

        // create units
        UnitRequestDto unitRequestDtoOne = new UnitRequestDto();
        unitRequestDtoOne.setName("1L");
        // 500
        unitRequestDtoOne.setPrice(500);
        unitRequestDtoOne.setToBaseUnit(1);

        UnitRequestDto unitRequestDtoTwo = new UnitRequestDto();
        unitRequestDtoTwo.setName("2L");
        unitRequestDtoTwo.setPrice(200);
        unitRequestDtoTwo.setToBaseUnit(2);

        List<UnitRequestDto> unitRequestDtoMocks = new ArrayList<>();

        unitRequestDtoMocks.add(unitRequestDtoOne);
        unitRequestDtoMocks.add(unitRequestDtoTwo);

        this.setupProductsWithUnits(unitRequestDtoMocks);
    }

    @Test
    public void createRestock_ShouldRestockStock_status200() throws Exception {
        RestockRequestDto restockRequestDto = new RestockRequestDto();


        RestockItemRequestDto itemOne = new RestockItemRequestDto();
        itemOne.setQuantity(1000);
        itemOne.setStatus(StockUpdate.RESTOCK);
        itemOne.setUnitId(unitRequestDtos.get(0).getId());

        RestockItemRequestDto itemTwo = new RestockItemRequestDto();
        itemTwo.setQuantity(2000);
        itemTwo.setStatus(StockUpdate.RESTOCK);
        itemTwo.setUnitId(unitRequestDtos.get(1).getId());

        List<RestockItemRequestDto> items = new ArrayList<>();
        items.add(itemOne);
        items.add(itemTwo);

        restockRequestDto.setItems(items);

        String json = objectMapper.writeValueAsString(restockRequestDto);
        this.mockMvc.perform(
                post("/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(status().isOk());

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(0).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(itemOne.getQuantity())
        );

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(1).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(itemTwo.getQuantity())
        );
    }

    @Test
    public void createRestock_ShouldDeductStock_status200() throws Exception {
        RestockRequestDto restockRequestDto = new RestockRequestDto();


        RestockItemRequestDto itemOne = new RestockItemRequestDto();
        itemOne.setQuantity(1000);
        itemOne.setStatus(StockUpdate.RESTOCK);
        itemOne.setUnitId(unitRequestDtos.get(0).getId());

        RestockItemRequestDto itemTwo = new RestockItemRequestDto();
        itemTwo.setQuantity(2000);
        itemTwo.setStatus(StockUpdate.RESTOCK);
        itemTwo.setUnitId(unitRequestDtos.get(1).getId());

        List<RestockItemRequestDto> items = new ArrayList<>();
        items.add(itemOne);
        items.add(itemTwo);

        restockRequestDto.setItems(items);

        String json = objectMapper.writeValueAsString(restockRequestDto);
        this.mockMvc.perform(
                post("/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(status().isOk());

        itemOne.setQuantity(250);
        itemOne.setStatus(StockUpdate.DEDUCT);
        itemTwo.setQuantity(500);
        itemTwo.setStatus(StockUpdate.DEDUCT);

        items.clear();

        items.add(itemOne);
        items.add(itemTwo);

        restockRequestDto.setItems(items);

        json = objectMapper.writeValueAsString(restockRequestDto);
        this.mockMvc.perform(
                post("/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(status().isOk());

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(0).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(750)
        );

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(1).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(1500)
        );
    }

    @Test
    public void createRestock_CompositeStatusSuccess_status200() throws Exception {
        RestockRequestDto restockRequestDto = new RestockRequestDto();


        RestockItemRequestDto itemOne = new RestockItemRequestDto();
        itemOne.setQuantity(1000);
        itemOne.setStatus(StockUpdate.RESTOCK);
        itemOne.setUnitId(unitRequestDtos.get(0).getId());

        RestockItemRequestDto itemTwo = new RestockItemRequestDto();
        itemTwo.setQuantity(2000);
        itemTwo.setStatus(StockUpdate.RESTOCK);
        itemTwo.setUnitId(unitRequestDtos.get(1).getId());

        List<RestockItemRequestDto> items = new ArrayList<>();
        items.add(itemOne);
        items.add(itemTwo);

        restockRequestDto.setItems(items);

        String json = objectMapper.writeValueAsString(restockRequestDto);
        this.mockMvc.perform(
                post("/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(status().isOk());

        itemOne.setQuantity(250);
        itemOne.setStatus(StockUpdate.RESTOCK);
        itemTwo.setQuantity(500);
        itemTwo.setStatus(StockUpdate.DEDUCT);

        items.clear();

        items.add(itemOne);
        items.add(itemTwo);

        restockRequestDto.setItems(items);

        json = objectMapper.writeValueAsString(restockRequestDto);
        this.mockMvc.perform(
                post("/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(status().isOk());

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(0).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(1250)
        );

        this.mockMvc.perform(
                get("/units/" + unitRequestDtos.get(1).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN"))
        ).andExpect(
                MockMvcResultMatchers.jsonPath("$.quantity")
                        .value(1500)
        );
    }

    private org.springframework.test.web.servlet.ResultActions restock(String requestId, Object... idQuantityStatus) throws Exception {
        List<java.util.Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < idQuantityStatus.length; i += 3) {
            items.add(java.util.Map.of(
                    "unitId", idQuantityStatus[i], "quantity", idQuantityStatus[i + 1], "status", idQuantityStatus[i + 2]));
        }
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("items", items);
        body.put("requestId", requestId);
        return this.mockMvc.perform(post("/restock")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN")));
    }

    private void expectStock(int unit, int quantity) throws Exception {
        this.mockMvc.perform(get("/units/" + unitRequestDtos.get(unit).getId())
                .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN")))
                .andExpect(MockMvcResultMatchers.jsonPath("$.quantity").value(quantity));
    }

    private org.springframework.test.web.servlet.ResultActions editUnit(int unit, long toBaseUnit, long quantity) throws Exception {
        UnitRequestDto dto = unitRequestDtos.get(unit);
        dto.setToBaseUnit(toBaseUnit);
        dto.setQuantity(quantity);
        MockMultipartFile file = new MockMultipartFile("data", "", "application/json", objectMapper.writeValueAsBytes(dto));
        return this.mockMvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/units/" + dto.getId())
                .file(file)
                .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN")));
    }

    @Test
    public void sameRequestTwice_addsStockOnce() throws Exception {
        String unit = unitRequestDtos.get(0).getId();
        restock("r1", unit, 1000, "RESTOCK").andExpect(status().isOk());
        restock("r1", unit, 1000, "RESTOCK").andExpect(status().isOk());
        expectStock(0, 1000);

        // same id, other items: refused, not silently dropped
        restock("r1", unit, 5000, "RESTOCK").andExpect(status().isConflict());
        expectStock(0, 1000);
    }

    @Test
    public void count_setsTheStockAndRemembersWhatItWas() throws Exception {
        String unit = unitRequestDtos.get(0).getId();
        restock(null, unit, 9000, "LOST").andExpect(status().isOk());
        expectStock(0, -9000);
        restock(null, unit, 4000, "COUNT").andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.items[0].stockBefore").value(-9000))
                .andExpect(MockMvcResultMatchers.jsonPath("$.user.id").value(userDto.getId()));
        expectStock(0, 4000);
        restock(null, unit, 0, "COUNT").andExpect(status().isOk());
        expectStock(0, 0);
    }

    @Test
    public void badRestocks_areRefused() throws Exception {
        String unit = unitRequestDtos.get(0).getId();
        restock(null, unit, -1, "RESTOCK").andExpect(status().isBadRequest());
        restock(null, unit, 0, "RESTOCK").andExpect(status().isBadRequest());
        restock(null, unit, 1, "SALE").andExpect(status().isBadRequest());
        restock(null, unit, 1, "COUNT", unit, 2, "COUNT").andExpect(status().isBadRequest());
        restock(null).andExpect(status().isBadRequest());
        expectStock(0, 0);
    }

    @Test
    public void editingASize_neverWritesStock() throws Exception {
        restock(null, unitRequestDtos.get(0).getId(), 1000, "RESTOCK").andExpect(status().isOk());
        editUnit(0, 1, 77).andExpect(status().isOk());
        expectStock(0, 1000);
    }

    @Test
    public void correctingASize_keepsTheNumberOfPacks() throws Exception {
        restock(null, unitRequestDtos.get(1).getId(), 10, "RESTOCK").andExpect(status().isOk());
        editUnit(1, 208, 0).andExpect(status().isOk()); // 2 → 208: 5 packs stay 5 packs
        expectStock(1, 1040);
        this.mockMvc.perform(get("/restock").with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN")))
                .andExpect(MockMvcResultMatchers.jsonPath("$.content[0].items[0].quantity").value(1040))
                .andExpect(MockMvcResultMatchers.jsonPath("$.content[0].items[0].unit.product.name").value("Engine Oil A"));
    }

    @Test
    public void aSizeWithHistory_cannotBeDeleted() throws Exception {
        restock(null, unitRequestDtos.get(0).getId(), 1000, "RESTOCK").andExpect(status().isOk());
        for (int i = 0; i < 2; i++) {
            this.mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .delete("/units/" + unitRequestDtos.get(i).getId())
                            .with(TestSecurityConfig.testJwt(userDto.getId(), "USER", "ADMIN")))
                    .andExpect(i == 0 ? status().isConflict() : status().isOk());
        }
    }
}
