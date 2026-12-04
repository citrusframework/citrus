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

package org.citrusframework.openapi.validator.util;

import java.util.Optional;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeDiagnosingMatcher;

import static org.hamcrest.Matchers.anything;

/**
 * Hamcrest matchers for {@link Optional}, used by the tests derived from openapi-request-validator-core in place
 * of {@code com.spotify:hamcrest-optional}.
 */
public final class OptionalMatchers {

    private OptionalMatchers() {
        // Static access only
    }

    /**
     * Matches an empty {@link Optional}.
     */
    public static <T> Matcher<Optional<T>> emptyOptional() {
        return new TypeSafeDiagnosingMatcher<>() {

            @Override
            protected boolean matchesSafely(Optional<T> item, Description mismatchDescription) {
                item.ifPresent(value -> mismatchDescription.appendText("was an Optional with value ").appendValue(value));
                return item.isEmpty();
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an empty Optional");
            }
        };
    }

    /**
     * Matches a non-empty {@link Optional}.
     */
    public static <T> Matcher<Optional<T>> optionalWithValue() {
        return optionalWithValue(anything());
    }

    /**
     * Matches a non-empty {@link Optional} whose value matches the given matcher.
     */
    public static <T> Matcher<Optional<T>> optionalWithValue(Matcher<? super T> valueMatcher) {
        return new TypeSafeDiagnosingMatcher<>() {

            @Override
            protected boolean matchesSafely(Optional<T> item, Description mismatchDescription) {
                if (item.isEmpty()) {
                    mismatchDescription.appendText("was an empty Optional");
                    return false;
                }

                if (!valueMatcher.matches(item.get())) {
                    mismatchDescription.appendText("was an Optional whose value ");
                    valueMatcher.describeMismatch(item.get(), mismatchDescription);
                    return false;
                }

                return true;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("an Optional with a value that is ").appendDescriptionOf(valueMatcher);
            }
        };
    }
}
