package org.citrusframework.openapi.generator.rest.petstore31.spring;

import static org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi.petStore31Specification;

import java.util.List;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.openapi.OpenApiRepository;
import org.citrusframework.openapi.OpenApiSpecification;
import org.citrusframework.openapi.testapi.ApiActionBuilderCustomizer;
import org.citrusframework.openapi.generator.rest.petstore31.request.PetApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi;

@Configuration
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "TIMESTAMP", comments = "Generator version: VERSION")
public class PetStore31BeanConfiguration {

    @Bean
    public OpenApiRepository petStore31OpenApiRepository() {
        var openApiRepository = new OpenApiRepository();
        openApiRepository.getOpenApiSpecifications().add(petStore31Specification);
        return openApiRepository;
    }

    @Bean
    public PetApi petApi(@Autowired(required = false) @Qualifier("petstore31.endpoint") Endpoint defaultEndpoint, @Autowired(required = false) List<ApiActionBuilderCustomizer> customizers) {
        return new PetApi(defaultEndpoint, customizers);
    }

}
