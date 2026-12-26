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

package org.citrusframework.functions;

import java.util.ArrayList;
import java.util.List;
import java.util.StringTokenizer;

/**
 * Helper class parsing a parameter string and converting the tokens to a parameter list.
 *
 */
public final class FunctionParameterHelper {

    /**
     * Prevent class instantiation.
     */
    private FunctionParameterHelper() {}

    /**
     * Convert a parameter string to a list of parameters.
     *
     * @param parameterString comma separated parameter string.
     * @return list of parameters.
     */
    public static List<String> getParameterList(String parameterString) {
        List<Token> tokens = tokenize(parameterString);

        List<String> postProcessed = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            StringBuilder processed = new StringBuilder(token.value());

            if (isOpeningQuote(tokens, i)) {
                // quoted parameter contains the delimiter, so join with the following tokens until the closing quote
                while (i + 1 < tokens.size()) {
                    Token next = tokens.get(++i);
                    // keep the original text between the tokens
                    processed.append(parameterString, token.end(), next.start()).append(next.value());
                    token = next;

                    if (next.value().endsWith("'")) {
                        break;
                    }
                }
            }

            postProcessed.add(cutOffSingleQuotes(processed.toString()));
        }

        return postProcessed;
    }

    /**
     * Checks if the token starts a quoted parameter that continues in the following tokens.
     */
    private static boolean isOpeningQuote(List<Token> tokens, int index) {
        String value = tokens.get(index).value();
        if (!value.equals("'")) {
            return value.startsWith("'") && !value.endsWith("'");
        }

        // a single quote on its own is a literal value, unless only delimiters separate it from the closing quote
        return index + 1 < tokens.size() && tokens.get(index + 1).value().equals("'");
    }

    /**
     * Splits the parameter string on commas, skipping empty tokens.
     */
    private static List<Token> tokenize(String parameterString) {
        List<Token> tokens = new ArrayList<>();

        int position = 0;
        StringTokenizer tok = new StringTokenizer(parameterString, ",", true);
        while (tok.hasMoreTokens()) {
            String raw = tok.nextToken();
            if (!raw.equals(",")) {
                String param = raw.trim();
                int start = position + raw.indexOf(param);
                tokens.add(new Token(cutOffSingleQuotes(param), start, start + param.length()));
            }
            position += raw.length();
        }

        return tokens;
    }

    private static String cutOffSingleQuotes(String param) {
        if (param.length() > 1 && param.charAt(0) == '\'' && param.charAt(param.length()-1) == '\'') {
            return param.substring(1, param.length()-1);
        }

        return param;
    }

    /**
     * Trimmed token value with its position in the parameter string.
     */
    private record Token(String value, int start, int end) {}
}
