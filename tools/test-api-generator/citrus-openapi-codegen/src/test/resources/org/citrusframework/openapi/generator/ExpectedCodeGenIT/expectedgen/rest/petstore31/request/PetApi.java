package org.citrusframework.openapi.generator.rest.petstore31.request;

import static java.lang.String.format;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static org.citrusframework.util.StringUtils.isEmpty;
import static org.citrusframework.util.StringUtils.isNotEmpty;

import static org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi.petStore31Specification;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.net.URL;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.openapi.OpenApiSpecification;
import org.citrusframework.openapi.testapi.ApiActionBuilderCustomizer;
import org.citrusframework.openapi.testapi.GeneratedApiOperationInfo;
import org.citrusframework.openapi.testapi.ParameterStyle;
import org.citrusframework.openapi.testapi.RestApiSendMessageActionBuilder;
import org.citrusframework.openapi.testapi.RestApiReceiveMessageActionBuilder;
import org.citrusframework.openapi.testapi.TestApiUtils;
import org.citrusframework.spi.Resource;
import org.citrusframework.openapi.testapi.GeneratedApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;

import org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi;
import org.citrusframework.openapi.generator.rest.petstore31.model.Pet;

@SuppressWarnings("unused")
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "TIMESTAMP", comments = "Generator version: VERSION")
public class PetApi implements GeneratedApi
{

    @Value("${" + "petstore31.base64-encode-api-key:#{false}}")
    private boolean base64EncodeApiKey;

    private final List<ApiActionBuilderCustomizer> customizers;

    /**
    * An optional default endpoint which will be passed into the requests.
    */
    private final Endpoint defaultEndpoint;

    public PetApi(@Nullable Endpoint defaultEndpoint)  {
        this(defaultEndpoint, emptyList());
    }

    public PetApi(@Nullable Endpoint defaultEndpoint, @Nullable List<ApiActionBuilderCustomizer> customizers)  {
        this.defaultEndpoint = defaultEndpoint;
        this.customizers = customizers;
    }

    public static PetApi petApi(Endpoint defaultEndpoint) {
        return new PetApi(defaultEndpoint);
    }

    @Override
    public String getApiTitle() {
        return "Swagger Petstore - OpenAPI 3.1";
    }

    @Override
    public String getApiVersion() {
        return "1.0.0";
    }

    @Override
    public String getApiPrefix() {
        return "PetStore31";
    }

    @Override
    public Map<String, String> getApiInfoExtensions() {
        return emptyMap();
    }

    @Override
    @Nullable
    public Endpoint getEndpoint() {
        return defaultEndpoint;
    }

    @Override
    public List<ApiActionBuilderCustomizer> getCustomizers() {
        return customizers;
    }



    /**
     * Builder with type safe required parameters.
     */
    public AddPetSendActionBuilder sendAddPet()   {
            return new AddPetSendActionBuilder(this);
    }

    public AddPetReceiveActionBuilder receiveAddPet(@NotNull HttpStatus statusCode)   {
        return new AddPetReceiveActionBuilder(this, Integer.toString(statusCode.value()));
    }

    public AddPetReceiveActionBuilder receiveAddPet(@NotNull String statusCode)   {
        return new AddPetReceiveActionBuilder(this,  statusCode);
    }


    /**
     * Builder with no parameters, to allow for all random value creation, if any parameters are required.
     */
    public GetPetByIdSendActionBuilder sendGetPetById()   {
            return new GetPetByIdSendActionBuilder(this, null);
    }

    /**
     * Builder with type safe required parameters.
     */
    public GetPetByIdSendActionBuilder sendGetPetById(Long petId)   {
            return new GetPetByIdSendActionBuilder(this, petId);
    }

    /**
     * Builder with required parameters as string, allowing dynamic content using citrus expressions.
     */
    public GetPetByIdSendActionBuilder sendGetPetById$(String petIdExpression )   {
            return new GetPetByIdSendActionBuilder(petIdExpression, this);
    }

    public GetPetByIdReceiveActionBuilder receiveGetPetById(@NotNull HttpStatus statusCode)   {
        return new GetPetByIdReceiveActionBuilder(this, Integer.toString(statusCode.value()));
    }

    public GetPetByIdReceiveActionBuilder receiveGetPetById(@NotNull String statusCode)   {
        return new GetPetByIdReceiveActionBuilder(this,  statusCode);
    }

    public static class AddPetSendActionBuilder extends
                RestApiSendMessageActionBuilder implements GeneratedApiOperationInfo {

        private static final String METHOD = "POST";

        private static final String ENDPOINT = "/api/v31/pet";

        private static final String OPERATION_NAME = "addPet";

        /**
         * Constructor with type safe required parameters.
         */
        public AddPetSendActionBuilder(PetApi petApi) {
            super(petApi, petStore31Specification, METHOD, ENDPOINT, OPERATION_NAME);
        }

        @Override
        public String getOperationName() {
            return OPERATION_NAME;
        }

        @Override
        public String getMethod() {
            return METHOD;
        }

        @Override
        public String getPath() {
            return ENDPOINT;
        }

        public AddPetSendActionBuilder(PetApi petApi, TestApiClientRequestMessageBuilder messageBuilder) {
            super(petApi, petStore31Specification, messageBuilder, messageBuilder.getMessage(), METHOD, ENDPOINT, OPERATION_NAME);
        }

        @Override
        public SendMessageAction doBuild() {

            if (getCustomizers() != null) {
                getCustomizers().forEach(customizer -> customizer.customizeRequestBuilder(this, this));
            }

            return super.doBuild();
        }
    }

    public static class AddPetReceiveActionBuilder extends
                        RestApiReceiveMessageActionBuilder implements GeneratedApiOperationInfo {

        private static final String METHOD = "POST";

        private static final String ENDPOINT = "/api/v31/pet";

        private static final String OPERATION_NAME = "addPet";

        public AddPetReceiveActionBuilder(PetApi petApi,  String statusCode) {
            super(petApi, petStore31Specification, METHOD, ENDPOINT, OPERATION_NAME, statusCode);
        }

        public AddPetReceiveActionBuilder(PetApi petApi, OpenApiClientResponseMessageBuilder messageBuilder) {
            super(petApi, petStore31Specification, messageBuilder, messageBuilder.getMessage(), METHOD, ENDPOINT, OPERATION_NAME);
        }

        @Override
        public String getOperationName() {
            return OPERATION_NAME;
        }

        @Override
        public String getMethod() {
            return METHOD;
        }

        @Override
        public String getPath() {
            return ENDPOINT;
        }

        @Override
        public ReceiveMessageAction doBuild() {

            if (getCustomizers() != null) {
                getCustomizers().forEach(customizer -> customizer.customizeResponseBuilder(this, this));
            }

            return super.doBuild();
        }

    }

    public static class GetPetByIdSendActionBuilder extends
                RestApiSendMessageActionBuilder implements GeneratedApiOperationInfo {

        private static final String METHOD = "GET";

        private static final String ENDPOINT = "/api/v31/pet/{petId}";

        private static final String OPERATION_NAME = "getPetById";

        /**
         * Constructor with type safe required parameters.
         */
        public GetPetByIdSendActionBuilder(PetApi petApi, Long petId) {
            super(petApi, petStore31Specification, METHOD, ENDPOINT, OPERATION_NAME);
            pathParameter("petId", petId, ParameterStyle.SIMPLE, false, false);
        }

        /**
         * Constructor with required parameters as string to allow for dynamic content.
         */
            public GetPetByIdSendActionBuilder(String petIdExpression, PetApi petApi) {
            super(petApi, petStore31Specification,  METHOD, ENDPOINT, OPERATION_NAME);
            pathParameter("petId", petIdExpression, ParameterStyle.SIMPLE, false, false);
        }

        @Override
        public String getOperationName() {
            return OPERATION_NAME;
        }

        @Override
        public String getMethod() {
            return METHOD;
        }

        @Override
        public String getPath() {
            return ENDPOINT;
        }

        /**
         * Constructor with required parameters as string to allow for dynamic content.
         */
        public GetPetByIdSendActionBuilder(PetApi petApi, TestApiClientRequestMessageBuilder messageBuilder, String petIdExpression) {
            super(petApi, petStore31Specification, messageBuilder, messageBuilder.getMessage(), METHOD, ENDPOINT, OPERATION_NAME);
            pathParameter("petId", petIdExpression, ParameterStyle.SIMPLE, false, false);
        }

        public GetPetByIdSendActionBuilder petId(Long petId) {
            pathParameter("petId", petId, ParameterStyle.SIMPLE, false, false);
            return this;
        }

        public GetPetByIdSendActionBuilder petId(String petIdExpression) {
            pathParameter("petId", petIdExpression, ParameterStyle.SIMPLE, false, false);
                return this;
        }

        @Override
        public SendMessageAction doBuild() {

            if (getCustomizers() != null) {
                getCustomizers().forEach(customizer -> customizer.customizeRequestBuilder(this, this));
            }

            return super.doBuild();
        }
    }

    public static class GetPetByIdReceiveActionBuilder extends
                        RestApiReceiveMessageActionBuilder implements GeneratedApiOperationInfo {

        private static final String METHOD = "GET";

        private static final String ENDPOINT = "/api/v31/pet/{petId}";

        private static final String OPERATION_NAME = "getPetById";

        public GetPetByIdReceiveActionBuilder(PetApi petApi,  String statusCode) {
            super(petApi, petStore31Specification, METHOD, ENDPOINT, OPERATION_NAME, statusCode);
        }

        public GetPetByIdReceiveActionBuilder(PetApi petApi, OpenApiClientResponseMessageBuilder messageBuilder) {
            super(petApi, petStore31Specification, messageBuilder, messageBuilder.getMessage(), METHOD, ENDPOINT, OPERATION_NAME);
        }

        @Override
        public String getOperationName() {
            return OPERATION_NAME;
        }

        @Override
        public String getMethod() {
            return METHOD;
        }

        @Override
        public String getPath() {
            return ENDPOINT;
        }

        @Override
        public ReceiveMessageAction doBuild() {

            if (getCustomizers() != null) {
                getCustomizers().forEach(customizer -> customizer.customizeResponseBuilder(this, this));
            }

            return super.doBuild();
        }

    }
}
