package org.citrusframework.openapi.generator.rest.petstore31.spring;

import static org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi.petStore31Specification;

import org.citrusframework.openapi.OpenApiSpecification;
import org.citrusframework.openapi.testapi.RestApiSendMessageActionBuilder;
import org.citrusframework.openapi.testapi.RestApiReceiveMessageActionBuilder;
import org.citrusframework.openapi.generator.rest.petstore31.request.PetApi;
import org.citrusframework.openapi.testapi.spring.RestApiReceiveMessageActionParser;
import org.citrusframework.openapi.testapi.spring.RestApiSendMessageActionParser;
import org.citrusframework.openapi.generator.rest.petstore31.PetStore31OpenApi;
import org.citrusframework.openapi.testapi.GeneratedApi;
import org.springframework.beans.factory.xml.NamespaceHandlerSupport;

@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "TIMESTAMP", comments = "Generator version: VERSION")
public class PetStore31NamespaceHandler extends NamespaceHandlerSupport {

    @Override
    public void init() {

            registerOperationParsers(PetApi.class,"add-pet", "addPet", "/pet",
                PetApi.AddPetSendActionBuilder.class,
                PetApi.AddPetReceiveActionBuilder.class,
                new String[]{  },
            new String[]{  });

            registerOperationParsers(PetApi.class,"get-pet-by-id", "getPetById", "/pet/{petId}",
                PetApi.GetPetByIdSendActionBuilder.class,
                PetApi.GetPetByIdReceiveActionBuilder.class,
                new String[]{ "petId" },
            new String[]{  });
    }

    private void registerOperationParsers(Class<? extends GeneratedApi> apiClass, String elementName, String operationName, String path,
        Class<? extends RestApiSendMessageActionBuilder> sendBeanClass,
        Class<? extends RestApiReceiveMessageActionBuilder> receiveBeanClass,
        String[] constructorParameters,
        String[] nonConstructorParameters) {

        RestApiSendMessageActionParser sendParser = new RestApiSendMessageActionParser(petStore31Specification, operationName,
            path,
            apiClass,
            sendBeanClass,
            receiveBeanClass,
            "petstore31.endpoint");
        sendParser.setConstructorParameters(constructorParameters);
        sendParser.setNonConstructorParameters(nonConstructorParameters);
        registerBeanDefinitionParser("send-"+elementName, sendParser);

        RestApiReceiveMessageActionParser receiveParser = new RestApiReceiveMessageActionParser(petStore31Specification,
        operationName, apiClass, receiveBeanClass, "petstore31.endpoint");
        registerBeanDefinitionParser("receive-"+elementName, receiveParser);
    }
}
