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

import java.util.ArrayList;
import java.util.List;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.TypeDescription;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.TestSourceLocation;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeId;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

/**
 * SnakeYAML constructor used by all Citrus YAML loaders. In addition to the default bean
 * construction it accepts a map shorthand wherever a list of name/value entries is
 * expected, e.g.
 *
 * <pre>
 * variables:
 *   greeting: hello
 * </pre>
 *
 * is rewritten to the equivalent list form before bean construction:
 *
 * <pre>
 * variables:
 *   - name: greeting
 *     value: hello
 * </pre>
 *
 * The shorthand applies to any {@code List<T>} bean property whose item type has writable
 * {@code name} and {@code value} properties, and only when every value in the map is a
 * scalar.
 */
public class CitrusYamlConstructor extends Constructor {

    private String sourceFilePath;

    public CitrusYamlConstructor(Class<?> root, LoaderOptions loadingConfig) {
        super(root, loadingConfig);

        yamlClassConstructors.put(NodeId.mapping, new NameValueShorthandConstructMapping());
    }

    /**
     * Sets the source file path reported along with action source locations.
     */
    public void setSourceFilePath(String sourceFilePath) {
        this.sourceFilePath = sourceFilePath;
    }

    /**
     * Gets the source file path reported along with action source locations.
     */
    public String getSourceFilePath() {
        return sourceFilePath;
    }

    /**
     * Registers the source location of each constructed test action with the
     * {@link TestActionSourceLocations} registry, based on the action node's start mark.
     */
    @Override
    protected Object constructObject(Node node) {
        Object result = super.constructObject(node);
        if (result instanceof TestActions testActions && testActions.get() != null) {
            Mark mark = node.getStartMark();
            if (mark != null) {
                TestActionSourceLocations.register(testActions.get(),
                        new TestSourceLocation(sourceFilePath, mark.getLine() + 1, mark.getColumn() + 1));
            }
        }
        return result;
    }

    /**
     * Rewrites name/value map shorthand nodes into the regular list form before the
     * default bean construction kicks in.
     */
    private class NameValueShorthandConstructMapping extends ConstructMapping {

        @Override
        protected Object constructJavaBean2ndStep(MappingNode node, Object object) {
            rewriteNameValueShorthand(node);
            return super.constructJavaBean2ndStep(node, object);
        }
    }

    /**
     * For every bean property of type {@code List<T>} where {@code T} is a name/value bean,
     * a mapping value node is rewritten into a sequence of name/value mappings.
     */
    private void rewriteNameValueShorthand(MappingNode node) {
        Class<?> beanType = node.getType();
        List<NodeTuple> tuples = node.getValue();
        for (int i = 0; i < tuples.size(); i++) {
            NodeTuple tuple = tuples.get(i);
            Node keyNode = tuple.getKeyNode();
            Node valueNode = tuple.getValueNode();
            if (!(keyNode instanceof ScalarNode) || !(valueNode instanceof MappingNode mapping)) {
                continue;
            }

            String key = ((ScalarNode) keyNode).getValue();
            try {
                TypeDescription memberDescription = typeDefinitions.get(beanType);
                Property property = memberDescription == null ? getPropertyUtils().getProperty(beanType, key)
                        : memberDescription.getProperty(key);

                Class<?>[] arguments = property.getActualTypeArguments();
                if (arguments == null || arguments.length != 1 || !isNameValueBean(arguments[0])) {
                    continue;
                }

                if (isScalarOnlyMapping(mapping)) {
                    tuples.set(i, new NodeTuple(keyNode, toNameValueSequence(mapping, arguments[0])));
                }
            } catch (YAMLException e) {
                // unknown or unreadable key - let SnakeYAML produce its regular error
            }
        }
    }

    /**
     * A bean qualifies for the shorthand when it has writable name and value properties.
     */
    private boolean isNameValueBean(Class<?> type) {
        try {
            return getPropertyUtils().getProperty(type, "name").isWritable()
                    && getPropertyUtils().getProperty(type, "value").isWritable();
        } catch (YAMLException e) {
            return false;
        }
    }

    /**
     * The shorthand only applies when every value in the map is a scalar, so non-scalar
     * values keep the regular (failing) behavior with its usual error message.
     */
    private boolean isScalarOnlyMapping(MappingNode node) {
        return node.getValue().stream().allMatch(tuple -> tuple.getValueNode() instanceof ScalarNode);
    }

    /**
     * Builds a sequence of name/value mappings from the given map node. Synthesized nodes
     * reuse the marks of the original node so errors still point at the user's YAML.
     */
    private SequenceNode toNameValueSequence(MappingNode mapping, Class<?> itemType) {
        List<Node> items = new ArrayList<>();
        for (NodeTuple tuple : mapping.getValue()) {
            List<NodeTuple> entry = List.of(
                    new NodeTuple(keywordScalar("name", mapping), tuple.getKeyNode()),
                    new NodeTuple(keywordScalar("value", mapping), tuple.getValueNode()));

            items.add(new MappingNode(Tag.MAP, true, entry, mapping.getStartMark(), mapping.getEndMark(),
                    DumperOptions.FlowStyle.BLOCK));
        }

        SequenceNode sequence = new SequenceNode(Tag.SEQ, true, items, mapping.getStartMark(),
                mapping.getEndMark(), DumperOptions.FlowStyle.BLOCK);
        sequence.setListType(itemType);
        return sequence;
    }

    private ScalarNode keywordScalar(String keyword, MappingNode mapping) {
        return new ScalarNode(Tag.STR, keyword, mapping.getStartMark(), mapping.getEndMark(),
                DumperOptions.ScalarStyle.PLAIN);
    }
}
