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

package org.citrusframework.yaml;

import java.beans.Introspector;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.yaml.snakeyaml.constructor.ConstructorException;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.introspector.PropertyUtils;

/**
 * Translates raw SnakeYAML load exceptions into one short error message that names the
 * location, the offending key and the expected shape, so callers can recover without
 * reading through nested exception chains.
 */
public final class YamlErrorTranslator {

    private static final Pattern UNABLE_TO_FIND_PROPERTY =
            Pattern.compile("Unable to find property '([^']+)' on class: ([\\w.$]+)");

    private static final Pattern CANNOT_CREATE_PROPERTY =
            Pattern.compile("Cannot create property=([^ ]+) for JavaBean=([\\w.$]+)@");

    private static final PropertyUtils PROPERTY_UTILS = new PropertyUtils();

    private YamlErrorTranslator() {
        // static utility
    }

    /**
     * Translates the given SnakeYAML exception into a short Citrus runtime exception. The
     * original exception is preserved as cause. Never throws by itself: any failure to
     * introspect the failing bean degrades to the generic form.
     */
    public static CitrusRuntimeException translate(YAMLException exception) {
        MarkedYAMLException deepest = null;
        Throwable detail = exception;
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof MarkedYAMLException marked) {
                deepest = marked;
            }
            detail = current;
        }

        if (deepest == null) {
            return new CitrusRuntimeException(detail.getMessage(), exception);
        }

        String location = location(deepest.getProblemMark());

        Matcher unknownKey = UNABLE_TO_FIND_PROPERTY.matcher(String.valueOf(deepest.getProblem()));
        if (unknownKey.find()) {
            return unknownKey(location, unknownKey.group(1), unknownKey.group(2), exception);
        }

        String beanType = null;
        String property = null;
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof ConstructorException constructorException) {
                Matcher candidate = CANNOT_CREATE_PROPERTY.matcher(constructorException.getContext());
                if (candidate.find() && isNameValueListProperty(candidate.group(2), candidate.group(1))) {
                    beanType = candidate.group(2);
                    property = candidate.group(1);
                }
            }
        }

        if (property != null) {
            return nameValueShape(location, property, beanType, exception);
        }

        String problem = deepest.getProblem();
        if (problem == null) {
            problem = setterErrorMessage(deepest);
        }

        if (problem == null) {
            return new CitrusRuntimeException(location + deepest.getClass().getSimpleName(), exception);
        }

        return new CitrusRuntimeException(location + problem.lines().findFirst().orElse(""), exception);
    }

    /**
     * A bean setter that rejects a value surfaces below the marked exception, wrapped in an
     * {@link InvocationTargetException}. Its own message names the cause, so the first message
     * below the marked exception wins over the setter's wrapped causes.
     */
    private static String setterErrorMessage(MarkedYAMLException deepest) {
        for (Throwable current = deepest.getCause(); current != null; current = current.getCause()) {
            if (!(current instanceof InvocationTargetException)
                    && current.getMessage() != null && !current.getMessage().isBlank()) {
                return current.getMessage();
            }
        }
        return null;
    }

    private static String location(Mark mark) {
        if (mark == null) {
            return "";
        }
        return "line " + (mark.getLine() + 1) + ", column " + (mark.getColumn() + 1) + ": ";
    }

    private static CitrusRuntimeException unknownKey(String location, String key, String beanType,
            YAMLException cause) {
        StringBuilder expected = new StringBuilder();
        try {
            writableKeys(Class.forName(beanType)).forEach(name -> {
                if (!expected.isEmpty()) {
                    expected.append(", ");
                }
                expected.append(name);
            });
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new CitrusRuntimeException(location + "unknown key '" + key + "'", cause);
        }

        return new CitrusRuntimeException("""
                %sunknown key '%s' in '%s'
                  expected one of: %s""".formatted(location, key, simpleName(beanType), expected), cause);
    }

    private static CitrusRuntimeException nameValueShape(String location, String property, String beanType,
            YAMLException cause) {
        return new CitrusRuntimeException("""
                %scannot create property '%s' in '%s'
                  expected a list of name/value entries or a map of name: value
                  example:
                    %s:
                      name-key: value""".formatted(location, property, simpleName(beanType), property), cause);
    }

    /**
     * The property is a name/value list property when its type is {@code List<T>} and
     * {@code T} has writable name and value properties. The YAML key may be kebab-case
     * while the bean property is camelCase, so the lookup falls back to the same
     * dash-to-camelCase conversion the loaders install.
     */
    private static boolean isNameValueListProperty(String beanType, String property) {
        try {
            Class<?> type = Class.forName(beanType);
            synchronized (PROPERTY_UTILS) {
                Property listProperty;
                try {
                    listProperty = PROPERTY_UTILS.getProperty(type, property);
                } catch (YAMLException e) {
                    listProperty = PROPERTY_UTILS.getProperty(type, camelCase(property));
                }

                Class<?>[] arguments = listProperty.getActualTypeArguments();
                return arguments != null && arguments.length == 1 && isNameValueBean(arguments[0]);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /**
     * A bean qualifies for the shorthand when it has writable name and value properties.
     */
    private static boolean isNameValueBean(Class<?> type) {
        try {
            synchronized (PROPERTY_UTILS) {
                return PROPERTY_UTILS.getProperty(type, "name").isWritable()
                        && PROPERTY_UTILS.getProperty(type, "value").isWritable();
            }
        } catch (YAMLException e) {
            return false;
        }
    }

    private static String camelCase(String name) {
        if (name.indexOf('-') < 0) {
            return name;
        }

        StringBuilder result = new StringBuilder();
        for (String part : name.split("-")) {
            if (result.isEmpty()) {
                result.append(part);
            } else {
                result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return result.toString();
    }

    /**
     * Lists the keys the YAML loader accepts for the given bean type. SnakeYAML's
     * {@link PropertyUtils#getProperties} filters to readable properties, but the Citrus
     * YAML beans are setter-only, so this mirrors the loader's lookup: every instance
     * setter on the type, its super types and its interfaces is a valid key.
     */
    private static List<String> writableKeys(Class<?> type) {
        Set<String> keys = new TreeSet<>();
        collectWritableKeys(type, keys, new HashSet<>());
        return new ArrayList<>(keys);
    }

    private static void collectWritableKeys(Class<?> type, Set<String> keys,
            Set<Class<?>> visited) {
        if (type == null || !visited.add(type)) {
            return;
        }

        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().startsWith("set") && method.getName().length() > 3
                    && method.getParameterCount() == 1
                    && !Modifier.isStatic(method.getModifiers())) {
                keys.add(Introspector.decapitalize(method.getName().substring(3)));
            }
        }

        collectWritableKeys(type.getSuperclass(), keys, visited);
        for (Class<?> implemented : type.getInterfaces()) {
            collectWritableKeys(implemented, keys, visited);
        }
    }

    private static String simpleName(String fqcn) {
        int lastDot = fqcn.lastIndexOf('.');
        return lastDot < 0 ? fqcn : fqcn.substring(lastDot + 1);
    }
}
