package org.citrusframework.openapi.generator.rest.petstore.request;

import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;

@SuppressWarnings("unused")
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "2026-11-28T23:40:14.552389+02:00[Europe/Chisinau]", comments = "Generator version: 7.27.0")public class PetApiXmlActions {

    @XmlRootElement(name = "send-add-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class AddPetSend extends GeneratedApiXmlAction {

        public AddPetSend() {
            super("send-add-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-add-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class AddPetReceive extends GeneratedApiXmlAction {

        public AddPetReceive() {
            super("receive-add-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-delete-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeletePetSend extends GeneratedApiXmlAction {

        public DeletePetSend() {
            super("send-delete-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-delete-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeletePetReceive extends GeneratedApiXmlAction {

        public DeletePetReceive() {
            super("receive-delete-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-find-pets-by-status", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class FindPetsByStatusSend extends GeneratedApiXmlAction {

        public FindPetsByStatusSend() {
            super("send-find-pets-by-status",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-find-pets-by-status", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class FindPetsByStatusReceive extends GeneratedApiXmlAction {

        public FindPetsByStatusReceive() {
            super("receive-find-pets-by-status",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-find-pets-by-tags", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class FindPetsByTagsSend extends GeneratedApiXmlAction {

        public FindPetsByTagsSend() {
            super("send-find-pets-by-tags",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-find-pets-by-tags", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class FindPetsByTagsReceive extends GeneratedApiXmlAction {

        public FindPetsByTagsReceive() {
            super("receive-find-pets-by-tags",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-get-pet-by-id", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetPetByIdSend extends GeneratedApiXmlAction {

        public GetPetByIdSend() {
            super("send-get-pet-by-id",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-pet-by-id", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetPetByIdReceive extends GeneratedApiXmlAction {

        public GetPetByIdReceive() {
            super("receive-get-pet-by-id",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-update-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdatePetSend extends GeneratedApiXmlAction {

        public UpdatePetSend() {
            super("send-update-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-update-pet", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdatePetReceive extends GeneratedApiXmlAction {

        public UpdatePetReceive() {
            super("receive-update-pet",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-update-pet-with-form", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdatePetWithFormSend extends GeneratedApiXmlAction {

        public UpdatePetWithFormSend() {
            super("send-update-pet-with-form",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-update-pet-with-form", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdatePetWithFormReceive extends GeneratedApiXmlAction {

        public UpdatePetWithFormReceive() {
            super("receive-update-pet-with-form",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
    @XmlRootElement(name = "send-upload-file", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UploadFileSend extends GeneratedApiXmlAction {

        public UploadFileSend() {
            super("send-upload-file",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }

    @XmlRootElement(name = "receive-upload-file", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UploadFileReceive extends GeneratedApiXmlAction {

        public UploadFileReceive() {
            super("receive-upload-file",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                PetApi.class);
        }
    }
}
