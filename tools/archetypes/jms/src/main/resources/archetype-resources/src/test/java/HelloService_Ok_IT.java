package ${package};

import org.testng.annotations.Test;

import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.testng.spring.TestNGCitrusSpringSupport;

/**
 * This is a sample Citrus integration test using SOAP client and server.
 */
@Test
public class HelloService_Ok_IT extends TestNGCitrusSpringSupport {

    @CitrusTestSource(type = TestLoader.XML, name = "HelloService_Ok_IT")
    public void helloServiceOk() {}
}
