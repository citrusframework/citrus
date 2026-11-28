package org.citrusframework.openapi.generator.rest.petstore.request;

import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;

@SuppressWarnings("unused")
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "2026-11-28T23:40:14.552389+02:00[Europe/Chisinau]", comments = "Generator version: 7.27.0")public class StoreApiXmlActions {

    @XmlRootElement(name = "send-delete-order", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeleteOrderSend extends GeneratedApiXmlAction {

        public DeleteOrderSend() {
            super("send-delete-order",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }

    @XmlRootElement(name = "receive-delete-order", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeleteOrderReceive extends GeneratedApiXmlAction {

        public DeleteOrderReceive() {
            super("receive-delete-order",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }
    @XmlRootElement(name = "send-get-inventory", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetInventorySend extends GeneratedApiXmlAction {

        public GetInventorySend() {
            super("send-get-inventory",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-inventory", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetInventoryReceive extends GeneratedApiXmlAction {

        public GetInventoryReceive() {
            super("receive-get-inventory",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }
    @XmlRootElement(name = "send-get-order-by-id", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetOrderByIdSend extends GeneratedApiXmlAction {

        public GetOrderByIdSend() {
            super("send-get-order-by-id",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-order-by-id", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetOrderByIdReceive extends GeneratedApiXmlAction {

        public GetOrderByIdReceive() {
            super("receive-get-order-by-id",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }
    @XmlRootElement(name = "send-place-order", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class PlaceOrderSend extends GeneratedApiXmlAction {

        public PlaceOrderSend() {
            super("send-place-order",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }

    @XmlRootElement(name = "receive-place-order", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class PlaceOrderReceive extends GeneratedApiXmlAction {

        public PlaceOrderReceive() {
            super("receive-place-order",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                StoreApi.class);
        }
    }
}
