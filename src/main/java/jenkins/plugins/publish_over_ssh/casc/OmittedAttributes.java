/*
 * The MIT License
 *
 * Copyright (C) 2010-2011 by Anthony Robinson
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package jenkins.plugins.publish_over_ssh.casc;

import io.jenkins.plugins.casc.model.Mapping;

/**
 * Fills in YAML attributes that were left out, before JCasC binds them to constructor parameters. For an omitted
 * parameter JCasC passes 0 or {@code null}, which is not always the default that the configuration form submits.
 */
final class OmittedAttributes {

    private OmittedAttributes() { }

    /**
     * Returns the mapping to construct an object from: the given one, with {@code defaultValue} added under
     * {@code key} if the YAML omitted that key. A value given in the YAML is kept, including an explicit 0.
     */
    static Mapping withDefault(final Mapping mapping, final String key, final Number defaultValue) {
        if (mapping.containsKey(key)) {
            return mapping;
        }
        final Mapping target = writable(mapping);
        target.put(key, defaultValue);
        return target;
    }

    /**
     * Returns the mapping to construct an object from: the given one, with {@code defaultValue} added under
     * {@code key} if the YAML omitted that key. A value given in the YAML is kept, including an empty string.
     */
    static Mapping withDefault(final Mapping mapping, final String key, final String defaultValue) {
        if (mapping.containsKey(key)) {
            return mapping;
        }
        final Mapping target = writable(mapping);
        target.put(key, defaultValue);
        return target;
    }

    // JCasC passes the shared Mapping.EMPTY constant for an absent node, so that one must not be added to
    private static Mapping writable(final Mapping mapping) {
        return mapping == Mapping.EMPTY ? new Mapping() : mapping;
    }
}
