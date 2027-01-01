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

package org.citrusframework.jbang.cli.version;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares Citrus version numbers including milestone or release candidate qualifiers.
 */
public final class VersionComparator implements Comparator<String> {

    public static final VersionComparator INSTANCE = new VersionComparator();

    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z]+|\\d+");

    private VersionComparator() {
    }

    @Override
    public int compare(String left, String right) {
        return compareVersions(left, right);
    }

    public static int compareVersions(String left, String right) {
        ParsedVersion l = ParsedVersion.parse(left);
        ParsedVersion r = ParsedVersion.parse(right);

        int max = Math.max(l.numbers.size(), r.numbers.size());
        for (int i = 0; i < max; i++) {
            int lv = i < l.numbers.size() ? l.numbers.get(i) : 0;
            int rv = i < r.numbers.size() ? r.numbers.get(i) : 0;
            int comparison = Integer.compare(lv, rv);
            if (comparison != 0) {
                return comparison;
            }
        }

        if (l.qualifier.isEmpty() && r.qualifier.isEmpty()) {
            return 0;
        }
        if (l.qualifier.isEmpty()) {
            return 1;
        }
        if (r.qualifier.isEmpty()) {
            return -1;
        }

        List<String> leftTokens = tokens(l.qualifier);
        List<String> rightTokens = tokens(r.qualifier);
        int tokenCount = Math.max(leftTokens.size(), rightTokens.size());
        for (int i = 0; i < tokenCount; i++) {
            if (i >= leftTokens.size()) {
                return -1;
            }
            if (i >= rightTokens.size()) {
                return 1;
            }

            String lt = leftTokens.get(i);
            String rt = rightTokens.get(i);
            int comparison;
            if (isNumber(lt) && isNumber(rt)) {
                comparison = Long.compare(Long.parseLong(lt), Long.parseLong(rt));
            } else {
                comparison = Integer.compare(qualifierRank(lt), qualifierRank(rt));
                if (comparison == 0) {
                    comparison = lt.compareToIgnoreCase(rt);
                }
            }
            if (comparison != 0) {
                return comparison;
            }
        }

        return 0;
    }

    public static void validate(String version, String optionName) {
        if (version == null || version.isBlank() || !version.trim().matches("[vV]?\\d+(\\.\\d+)*(-[A-Za-z0-9.-]+)?([.+-].*)?")) {
            throw new IllegalArgumentException("Invalid %s value '%s'".formatted(optionName, version));
        }
    }

    private static List<String> tokens(String value) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(value);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        if (tokens.isEmpty()) {
            tokens.add(value);
        }
        return tokens;
    }

    private static boolean isNumber(String token) {
        return !token.isEmpty() && Character.isDigit(token.charAt(0));
    }

    private static int qualifierRank(String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "snapshot" -> 0;
            case "a", "alpha" -> 1;
            case "b", "beta" -> 2;
            case "m", "milestone" -> 3;
            case "cr", "rc" -> 5;
            default -> 4;
        };
    }

    private record ParsedVersion(List<Integer> numbers, String qualifier) {
        static ParsedVersion parse(String version) {
            String value = version == null ? "" : version.trim();
            if (value.startsWith("v") || value.startsWith("V")) {
                value = value.substring(1);
            }

            int plus = value.indexOf('+');
            if (plus >= 0) {
                value = value.substring(0, plus);
            }

            String numeric = value;
            String qualifier = "";
            int dash = value.indexOf('-');
            if (dash >= 0) {
                numeric = value.substring(0, dash);
                qualifier = value.substring(dash + 1);
            }

            List<Integer> numbers = new ArrayList<>();
            for (String part : numeric.split("\\.")) {
                if (!part.isEmpty() && part.chars().allMatch(Character::isDigit)) {
                    numbers.add(Integer.parseInt(part));
                } else {
                    break;
                }
            }
            return new ParsedVersion(numbers, qualifier);
        }
    }
}
