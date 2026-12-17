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

package org.citrusframework.spi;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resources.ByteArrayResource;
import org.citrusframework.spi.Resources.ClasspathResource;
import org.citrusframework.spi.Resources.FileSystemResource;
import org.citrusframework.spi.Resources.UrlResource;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

public class ResourcesTest {

    private static URI baseUri;
    private static URI baseFolderUri;
    private static URI fileWithContentUri;
    private static URI fileWithoutContentUri;
    private static URI nonExistingFileUri;

    @BeforeAll
    public static void beforeAll() throws URISyntaxException {
        Resource resource = Resources.create("/ResourcesTest");
        baseUri = resource.file().getParentFile().toURI();
        baseFolderUri = resource.file().toURI();

        fileWithContentUri = new URI(baseFolderUri + "FileWithContent.json");
        fileWithoutContentUri = new URI(baseFolderUri + "FileWithoutContent.txt");
        nonExistingFileUri = new URI(baseFolderUri + "NonExistingFile.txt");
    }

    @Test
    void classpathJarStreamSurvivesAnotherClassLoaderClosing(@TempDir Path tempDir) throws IOException {
        Path jar = tempDir.resolve("schemas.jar");
        String entry = "schemas/test.xsd";
        String content = "<schema/>";
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry(entry));
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }

        URL[] classpath = {jar.toUri().toURL()};
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        try (var reader = new URLClassLoader(classpath, null)) {
            Thread.currentThread().setContextClassLoader(reader);
            try (InputStream schema = Resources.fromClasspath(entry).getInputStream()) {
                try (var sibling = new URLClassLoader(classpath, null);
                     InputStream siblingSchema = sibling.getResourceAsStream(entry)) {
                    assertNotNull(siblingSchema);
                }
                assertEquals(content, new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            }
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    @Test
    void classpathJarStreamReleasesJarWhenCallerDoesNotClose() throws IOException {
        String entry = "schemas/test.xsd";
        String content = "<schema/>";
        AtomicBoolean jarReleased = new AtomicBoolean();

        URL jarUrl = URL.of(URI.create("jar:file:/schemas.jar!/" + entry), new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL url) {
                return new URLConnection(url) {
                    @Override
                    public void connect() {
                        // nothing to connect to
                    }

                    @Override
                    public InputStream getInputStream() {
                        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)) {
                            @Override
                            public void close() {
                                jarReleased.set(true);
                            }
                        };
                    }
                };
            }
        });

        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(new ClassLoader(null) {
                @Override
                protected URL findResource(String name) {
                    return entry.equals(name) ? jarUrl : null;
                }
            });

            InputStream neverClosed = Resources.fromClasspath(entry).getInputStream();

            assertTrue(jarReleased.get());
            assertEquals(content, new String(neverClosed.readAllBytes(), StandardCharsets.UTF_8));
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    @Test
    public void urlNullDoesNotExistTest() {
        assertFalse(new UrlResource(null).exists());
    }

    @Test
    public void classpathResourceTest() {
        Resource withContentResource = Resources.create(
            baseUri.relativize(fileWithContentUri).getPath());
        assertTrue(withContentResource.exists());

        Resource withoutContentResource = Resources.create(
            baseUri.relativize(fileWithoutContentUri).getPath());
        assertTrue(withoutContentResource.exists());

        Resource nonExistingResource = Resources.create(
            baseUri.relativize(nonExistingFileUri).getPath());
        assertFalse(nonExistingResource.exists());
    }

    @Test
    public void byteArrayResourceTest() {
        Resource byteArrayResource = new ByteArrayResource(new byte[100]);
        assertEquals(byteArrayResource.location(), "");
        assertTrue(byteArrayResource.exists());
        assertTrue(byteArrayResource.getInputStream() instanceof ByteArrayInputStream);
        assertThrows(UnsupportedOperationException.class, byteArrayResource::file);
    }

    @Test
    public void defaultFileSystemResourceTest() {
        Resource resource = Resources.create("/ResourcesTest");
        File resourceFolder = resource.file();

        assertTrue(resourceFolder.exists());
        assertTrue(resourceFolder.isDirectory());

        Resource withContentResource = Resources.create(fileWithContentUri.getPath());
        assertTrue(withContentResource instanceof FileSystemResource);
        assertTrue(withContentResource.exists());

        Resource withoutContentResource = Resources.create(fileWithoutContentUri.getPath());
        assertTrue(withoutContentResource instanceof FileSystemResource);
        assertTrue(withoutContentResource.exists());

        Resource nonExistingResource = Resources.create(nonExistingFileUri.getPath());
        assertTrue(nonExistingResource instanceof ClasspathResource);
        assertFalse(nonExistingResource.exists());
    }

    @Test
    public void fileSystemResourceTest() throws IOException {
        Resource resource = Resources.create("/ResourcesTest");
        File file = resource.file();

        assertTrue(file.exists());
        assertTrue(file.isDirectory());

        Resource withContentResource = Resources.create(fileWithContentUri.toString());
        assertTrue(withContentResource instanceof FileSystemResource);
        assertTrue(withContentResource.exists());
        assertEquals(fileWithContentUri, withContentResource.getURI());
        assertEquals(new File(fileWithContentUri).getPath(), withContentResource.location());
        try (InputStream inputStream = withContentResource.getInputStream()) {
            assertNotNull(inputStream);
        }

        Resource withoutContentResource = Resources.create(fileWithoutContentUri.toString());
        assertTrue(withoutContentResource instanceof FileSystemResource);
        assertTrue(withoutContentResource.exists());
        try (InputStream inputStream = withoutContentResource.getInputStream()) {
            assertNotNull(inputStream);
        }

        Resource nonExistingResource = Resources.create(nonExistingFileUri.toString());
        assertTrue(nonExistingResource instanceof FileSystemResource);
        assertFalse(nonExistingResource.exists());
        assertThrows(CitrusRuntimeException.class, nonExistingResource::getInputStream);

        assertThrows(UnsupportedOperationException.class, () -> new FileSystemResource(new File(baseFolderUri)).getInputStream());
    }

    @Test
    public void urlResourceTest() throws MalformedURLException {
        Resource httpResource = Resources.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context");
        assertTrue(httpResource instanceof UrlResource);

        URL withContentUrlMock = spy(fileWithContentUri.toURL());
        UrlResource withContentResource = new UrlResource(withContentUrlMock);
        assertTrue(withContentResource.exists());
        assertEquals(new File(fileWithContentUri), withContentResource.file());
        assertEquals(fileWithContentUri.toURL().toString(), withContentResource.location());

        URL withoutContentUrlMock = spy(fileWithoutContentUri.toURL());
        UrlResource withoutContentResource = new UrlResource(withoutContentUrlMock);
        assertTrue(withoutContentResource.exists());
        assertEquals(new File(fileWithoutContentUri), withoutContentResource.file());

        URL nonExistingUrlMock = spy(nonExistingFileUri.toURL());
        UrlResource nonExistingResource = new UrlResource(nonExistingUrlMock);
        assertFalse(nonExistingResource.exists());
        assertEquals(new File(nonExistingFileUri), nonExistingResource.file());
    }

    @Test
    public void urlResourceExistsOnConnectionTest() throws IOException {
        URL withContentUrlMock = spy(URI.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context").toURL());
        HttpURLConnection urlConnectionMock = mock(HttpURLConnection.class);
        doReturn(urlConnectionMock).when(withContentUrlMock).openConnection();
        doReturn(HttpURLConnection.HTTP_OK).when(urlConnectionMock).getResponseCode();
        assertTrue(new UrlResource(withContentUrlMock).exists());
    }

    @Test
    public void urlResourceNotExistsOnConnectionFailureTest() throws IOException {
        URL withContentUrlMock = spy(URI.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context").toURL());
        HttpURLConnection urlConnectionMock = mock(HttpURLConnection.class);
        doReturn(urlConnectionMock).when(withContentUrlMock).openConnection();
        doReturn(HttpURLConnection.HTTP_INTERNAL_ERROR).when(urlConnectionMock).getResponseCode();
        assertFalse(new UrlResource(withContentUrlMock).exists());
    }

    @Test
    public void uriSyntaxThrowsCitrusRuntimeException()
        throws MalformedURLException, URISyntaxException {
        URL withContentUrlMock = spy(fileWithContentUri.toURL());
        doThrow(new URISyntaxException("xxxx", "Test Exception[uriSyntaxThrowsCitrusRuntimeException]"))
            .when(withContentUrlMock).toURI();
        UrlResource withContentResource = new UrlResource(withContentUrlMock);
        assertThrows(CitrusRuntimeException.class, withContentResource::exists);
    }

    @Test
    public void urlResourceNotExistsOnIOExceptionTest() throws IOException {
        URL withContentUrlMock = spy(URI.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context").toURL());
        doThrow(new IOException("Test Exception[urlResourceNotExistsOnIoExceptionTest]"))
            .when(withContentUrlMock).openConnection();
        assertThrows(CitrusRuntimeException.class, () -> new UrlResource(withContentUrlMock).exists());
    }

    @Test
    public void urlResourceInputStreamTest() throws IOException {
        URL withContentUrlMock = spy(URI.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context").toURL());
        HttpURLConnection urlConnectionMock = mock(HttpURLConnection.class);
        InputStream inputStreamMock = mock(InputStream.class);

        doReturn(urlConnectionMock).when(withContentUrlMock).openConnection();
        doReturn(inputStreamMock).when(urlConnectionMock).getInputStream();
        assertEquals(inputStreamMock, new UrlResource(withContentUrlMock).getInputStream());

        verify(urlConnectionMock).disconnect();
    }

    @Test
    public void urlResourceInputStreamIOExceptionTest() throws IOException {
        URL withContentUrlMock = spy(URI.create(Resources.HTTP_RESOURCE_PREFIX + "//host/context").toURL());
        HttpURLConnection urlConnectionMock = mock(HttpURLConnection.class);

        doReturn(urlConnectionMock).when(withContentUrlMock).openConnection();

        doThrow(new IOException("Test Exception[urlResourceInputStreamIOExceptionTest]"))
            .when(urlConnectionMock).getInputStream();

        assertThrows(CitrusRuntimeException.class, () -> new UrlResource(withContentUrlMock).getInputStream());

        verify(urlConnectionMock).disconnect();
    }
}
