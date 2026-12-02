package org.citrusframework.openapi.generator.soap.bookservice.request;

import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;

@SuppressWarnings("unused")
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "2026-11-28T23:40:14.883606+02:00[Europe/Chisinau]", comments = "Generator version: 7.27.0")public class BookServiceSoapApiXmlActions {

    @XmlRootElement(name = "send-add-book", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class AddBookSend extends GeneratedApiXmlAction {

        public AddBookSend() {
            super("send-add-book",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }

    @XmlRootElement(name = "receive-add-book", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class AddBookReceive extends GeneratedApiXmlAction {

        public AddBookReceive() {
            super("receive-add-book",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }
    @XmlRootElement(name = "send-get-all-books", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class GetAllBooksSend extends GeneratedApiXmlAction {

        public GetAllBooksSend() {
            super("send-get-all-books",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-all-books", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class GetAllBooksReceive extends GeneratedApiXmlAction {

        public GetAllBooksReceive() {
            super("receive-get-all-books",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }
    @XmlRootElement(name = "send-get-book", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class GetBookSend extends GeneratedApiXmlAction {

        public GetBookSend() {
            super("send-get-book",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-book", namespace = "http://www.citrusframework.org/citrus-test-schema/bookservice-api")
    @XmlType
    public static class GetBookReceive extends GeneratedApiXmlAction {

        public GetBookReceive() {
            super("receive-get-book",
                "http://www.citrusframework.org/citrus-test-schema/bookservice-api",
                BookServiceSoapApi.class);
        }
    }
}
