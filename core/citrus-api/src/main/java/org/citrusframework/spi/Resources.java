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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;

import org.citrusframework.CitrusSettings;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.ClassLoaderHelper;

import static java.lang.String.format;

/**
 * Helps with resources of type classpath or file system.
 */
public class Resources {

    public static final String CLASSPATH_RESOURCE_PREFIX = "classpath:";
    public static final String FILESYSTEM_RESOURCE_PREFIX = "file:";

    public static final String JAR_RESOURCE_PREFIX = "jar:";
    public static final String HTTP_RESOURCE_PREFIX = "http:";

    private Resources() {
        // static access only
    }

    public static Resource create(String filePath) {
        if (filePath.startsWith(CLASSPATH_RESOURCE_PREFIX)) {
            return fromClasspath(filePath);
        } else if (filePath.startsWith(FILESYSTEM_RESOURCE_PREFIX)) {
            return fromFileSystem(filePath);
        } else if (filePath.startsWith(HTTP_RESOURCE_PREFIX) || filePath.startsWith(JAR_RESOURCE_PREFIX)) {
            try {
                return create(URI.create(filePath).toURL());
            } catch (MalformedURLException | IllegalArgumentException e) {
                throw new CitrusRuntimeException(e);
            }
        }

        Resource file = fromFileSystem(filePath);
        if (file.exists()) {
            return file;
        }

        if (!CitrusSettings.getWorkDir().isEmpty()) {
            file = fromFileSystem(CitrusSettings.getWorkDir() + File.separator + filePath);
            if (file.exists()) {
                return file;
            }
        }

        try {
            return fromClasspath(filePath);
        } catch (CitrusRuntimeException e) {
            throw new CitrusRuntimeException("Failed to resolve file resource from file path: %s".formatted(filePath), e);
        }
    }

    public static Resource create(String filePath, Class<?> contextClass) {
        return fromClasspath(filePath, contextClass);
    }

    public static Resource create(byte[] content) {
        return new ByteArrayResource(content);
    }

    public static Resource create(File file) {
        return new FileSystemResource(file);
    }

    public static Resource create(URL url) {
        return new UrlResource(url);
    }

    public static Resource fromClasspath(String filePath) {
        return new ClasspathResource(filePath);
    }

    public static Resource fromClasspath(String filePath, Class<?> contextClass) {
        return fromClasspath(contextClass.getPackageName().replace(".", "/") + "/" + filePath);
    }

    public static Resource fromFileSystem(String filePath) {
        return new FileSystemResource(filePath);
    }

    /**
     * Removes leading resource type information from given file path for classpath and file system
     * typed resources.
     *
     * @param filePath
     * @return
     */
    private static String getRawPath(String filePath) {
        if (filePath.startsWith(CLASSPATH_RESOURCE_PREFIX)) {
            return filePath.substring(CLASSPATH_RESOURCE_PREFIX.length());
        }

        if (filePath.startsWith(FILESYSTEM_RESOURCE_PREFIX)) {
            return filePath.substring(FILESYSTEM_RESOURCE_PREFIX.length());
        }

        return filePath;
    }

    /**
         * Resource loaded from classpath.
         */
        public record ClasspathResource(String location) implements Resource {

            private static final ClasspathResourceResolver resolver = new ClasspathResourceResolver();

            public ClasspathResource(String location) {
                String raw = getRawPath(location).replace("\\", "/");

                if (raw.startsWith("/")) {
                    this.location = raw.substring(1);
                } else {
                    this.location = raw;
                }
            }

            @Override
            public boolean exists() {
                return this.getURI() != null;
            }

            @Override
            public InputStream getInputStream() {
                ClassLoader loader = ClassLoaderHelper.getClassLoader();
                URL url = loader.getResource(location);
                if (url != null && "jar".equals(url.getProtocol())) {
                    // Bypass the shared JarFile cache, another URLClassLoader may close a cached JarFile at any time.
                    // Read the entry into memory, so the jar is released even if callers do not close the stream.
                    try (InputStream in = new UrlResource(url).getInputStream()) {
                        return new ByteArrayInputStream(in.readAllBytes());
                    } catch (IOException e) {
                        throw new CitrusRuntimeException(format("Failed to read classpath resource '%s'", location), e);
                    }
                }
                return loader.getResourceAsStream(location);
            }

            @Override
            public File file() {
                if (!exists()) {
                    throw new CitrusRuntimeException(format("Failed to load classpath resource '%s' - does not exist", location));
                }

                File found = resolver.getResource(location);
                if (found == null) {
                    throw new CitrusRuntimeException(format("Failed to load classpath resource '%s' - does not exist", location));
                }
                return found;
            }

            @Override
            public URI getURI() {
                URL url = ClassLoaderHelper.getClassLoader().getResource(location);
                try {
                    return url != null ? url.toURI() : null;
                } catch (URISyntaxException e) {
                    throw new CitrusRuntimeException("Failed to load classpath resource", e);
                }
            }
        }

    /**
     * Resource with given byte array content.
     */
    public static class ByteArrayResource implements Resource {

        private final byte[] content;

        public ByteArrayResource(byte[] content) {
            this.content = content;
        }

        @Override
        public String location() {
            return "";
        }

        @Override
        public boolean exists() {
            return true;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public File file() {
            throw new UnsupportedOperationException(
                "ByteArrayResource does not provide access to a file");
        }
    }

    /**
     * Resource on the file system.
     */
    public record FileSystemResource(File file) implements Resource {

        public FileSystemResource(String path) {
            this(new File(getRawPath(path)));
        }

        @Override
        public String location() {
            return file.getPath();
        }

        @Override
        public URI getURI() {
            return file.toURI();
        }

        @Override
        public boolean exists() {
            return file.exists();
        }

        @Override
        public InputStream getInputStream() {
            if (!exists()) {
                throw new CitrusRuntimeException(file + " does not exists");
            }

            if (file.isDirectory()) {
                throw new UnsupportedOperationException(file + " is a directory");
            }

            try {
                return new FileInputStream(file);
            } catch (FileNotFoundException e) {
                throw new CitrusRuntimeException(file + " does not exists", e);
            }
        }
    }

    public static class UrlResource implements Resource {

        private final URL url;

        public UrlResource(URL url) {
            this.url = url;
        }

        @Override
        public String location() {
            return url.toString();
        }

        @Override
        public boolean exists() {
            if (url == null) {
                return false;
            }

            if ("file".equals(url.getProtocol())) {
                try {
                    // If we have a protocol, it means that the url is
                    // absolute and the file should be resolvable.
                    return new File(url.toURI()).exists();
                } catch (URISyntaxException e) {
                    throw new CitrusRuntimeException("Unable to parse absolute file url: " + url);
                }
            }

            URLConnection connection = null;
            try {
                connection = url.openConnection();
                if (connection instanceof HttpURLConnection httpURLConnection) {
                    return httpURLConnection.getResponseCode() == HttpURLConnection.HTTP_OK;
                }

                return connection.getContentLengthLong() > 0;
            } catch (IOException e) {
                throw new CitrusRuntimeException(e);
            } finally {
                // close the http connection to avoid
                // leaking gaps in case of an exception
                if (connection instanceof HttpURLConnection httpURLConnection) {
                    httpURLConnection.disconnect();
                }
            }
        }

        @Override
        public InputStream getInputStream() {
            URLConnection connection = null;
            try {
                connection = url.openConnection();
                connection.setUseCaches(false);
                return connection.getInputStream();
            } catch (IOException e) {
                throw new CitrusRuntimeException(e);
            } finally {
                // close the http connection to avoid
                // leaking gaps in case of an exception
                if (connection instanceof HttpURLConnection httpURLConnection) {
                    httpURLConnection.disconnect();
                }
            }
        }

        @Override
        public File file() {
            if (!"file".equals(url.getProtocol())) {
                throw new CitrusRuntimeException(
                    format("Failed to resolve to absolute file path because it does not reside in the file system: %s", url)
                );
            }
            try {
                return new File(url.toURI().getSchemeSpecificPart());
            } catch (URISyntaxException ex) {
                return new File(url.getFile());
            }
        }
    }
}
