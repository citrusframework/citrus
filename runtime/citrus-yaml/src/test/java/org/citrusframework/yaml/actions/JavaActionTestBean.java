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

package org.citrusframework.yaml.actions;

public class JavaActionTestBean {

    public static volatile JavaActionTestBean lastInstance;

    private final String text;
    private final int number;
    private final long longNumber;
    private final double doubleNumber;
    private final boolean flag;

    private String invokedText;
    private String[] invokedValues;
    private int invokedNumber;
    private long invokedLongNumber;
    private double invokedDoubleNumber;
    private boolean invokedFlag;

    public JavaActionTestBean() {
        this(null, 0, 0L, 0D, false);
    }

    public JavaActionTestBean(String text, Integer number, Long longNumber, Double doubleNumber, Boolean flag) {
        this.text = text;
        this.number = number;
        this.longNumber = longNumber;
        this.doubleNumber = doubleNumber;
        this.flag = flag;
        lastInstance = this;
    }

    public void invoke(String text) {
        this.invokedText = text;
    }

    public void invoke(String[] values, String text, Integer number, Long longNumber, Double doubleNumber, Boolean flag) {
        this.invokedValues = values;
        this.invokedText = text;
        this.invokedNumber = number;
        this.invokedLongNumber = longNumber;
        this.invokedDoubleNumber = doubleNumber;
        this.invokedFlag = flag;
    }

    public String getText() {
        return text;
    }

    public int getNumber() {
        return number;
    }

    public long getLongNumber() {
        return longNumber;
    }

    public double getDoubleNumber() {
        return doubleNumber;
    }

    public boolean isFlag() {
        return flag;
    }

    public String getInvokedText() {
        return invokedText;
    }

    public String[] getInvokedValues() {
        return invokedValues;
    }

    public int getInvokedNumber() {
        return invokedNumber;
    }

    public long getInvokedLongNumber() {
        return invokedLongNumber;
    }

    public double getInvokedDoubleNumber() {
        return invokedDoubleNumber;
    }

    public boolean isInvokedFlag() {
        return invokedFlag;
    }
}
