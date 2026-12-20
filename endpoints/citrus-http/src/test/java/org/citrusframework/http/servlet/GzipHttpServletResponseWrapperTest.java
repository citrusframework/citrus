/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.http.servlet;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GzipHttpServletResponseWrapperTest {

    private final GzipHttpServletResponseWrapper wrapper = new GzipHttpServletResponseWrapper(new MockHttpServletResponse());

    @Test
    void getWriterReturnsTheSameWriterOnEachCall() throws IOException {
        assertSame(wrapper.getWriter(), wrapper.getWriter());
    }

    @Test
    void getOutputStreamAfterGetWriterFails() throws IOException {
        wrapper.getWriter();

        assertThrows(IllegalStateException.class, wrapper::getOutputStream);
    }

    @Test
    void getWriterAfterGetOutputStreamFails() throws IOException {
        wrapper.getOutputStream();

        assertThrows(IllegalStateException.class, wrapper::getWriter);
    }
}
