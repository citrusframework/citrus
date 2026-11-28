package org.citrusframework.openapi.generator.rest.petstore.request;

import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;

@SuppressWarnings("unused")
@jakarta.annotation.Generated(value = "org.citrusframework.openapi.generator.CitrusJavaCodegen", date = "2026-11-28T23:40:14.552389+02:00[Europe/Chisinau]", comments = "Generator version: 7.27.0")public class UserApiXmlActions {

    @XmlRootElement(name = "send-create-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class CreateUserSend extends GeneratedApiXmlAction {

        public CreateUserSend() {
            super("send-create-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-create-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class CreateUserReceive extends GeneratedApiXmlAction {

        public CreateUserReceive() {
            super("receive-create-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-create-users-with-list-input", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class CreateUsersWithListInputSend extends GeneratedApiXmlAction {

        public CreateUsersWithListInputSend() {
            super("send-create-users-with-list-input",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-create-users-with-list-input", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class CreateUsersWithListInputReceive extends GeneratedApiXmlAction {

        public CreateUsersWithListInputReceive() {
            super("receive-create-users-with-list-input",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-delete-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeleteUserSend extends GeneratedApiXmlAction {

        public DeleteUserSend() {
            super("send-delete-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-delete-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class DeleteUserReceive extends GeneratedApiXmlAction {

        public DeleteUserReceive() {
            super("receive-delete-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-get-user-by-name", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetUserByNameSend extends GeneratedApiXmlAction {

        public GetUserByNameSend() {
            super("send-get-user-by-name",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-get-user-by-name", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class GetUserByNameReceive extends GeneratedApiXmlAction {

        public GetUserByNameReceive() {
            super("receive-get-user-by-name",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-login-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class LoginUserSend extends GeneratedApiXmlAction {

        public LoginUserSend() {
            super("send-login-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-login-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class LoginUserReceive extends GeneratedApiXmlAction {

        public LoginUserReceive() {
            super("receive-login-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-logout-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class LogoutUserSend extends GeneratedApiXmlAction {

        public LogoutUserSend() {
            super("send-logout-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-logout-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class LogoutUserReceive extends GeneratedApiXmlAction {

        public LogoutUserReceive() {
            super("receive-logout-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
    @XmlRootElement(name = "send-update-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdateUserSend extends GeneratedApiXmlAction {

        public UpdateUserSend() {
            super("send-update-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }

    @XmlRootElement(name = "receive-update-user", namespace = "http://www.citrusframework.org/citrus-test-schema/petstore-api")
    @XmlType
    public static class UpdateUserReceive extends GeneratedApiXmlAction {

        public UpdateUserReceive() {
            super("receive-update-user",
                "http://www.citrusframework.org/citrus-test-schema/petstore-api",
                UserApi.class);
        }
    }
}
