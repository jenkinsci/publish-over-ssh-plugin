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

import hudson.Extension;
import io.jenkins.plugins.casc.ConfigurationContext;
import io.jenkins.plugins.casc.ConfiguratorException;
import io.jenkins.plugins.casc.impl.configurators.DataBoundConfigurator;
import io.jenkins.plugins.casc.model.Mapping;
import jenkins.plugins.publish_over_ssh.options.SshOverrideTransferDefaults;
import jenkins.plugins.publish_over_ssh.options.SshPluginDefaults;
import jenkins.plugins.publish_over_ssh.options.SshTransferOptions;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;

/**
 * JCasC configurator for {@link SshOverrideTransferDefaults}. Gives an omitted {@code execTimeout} or
 * {@code patternSeparator} the plugin default. JCasC would otherwise pass 0 and {@code null}, and new jobs would
 * default to no exec timeout and an empty pattern separator.
 */
@Extension(optional = true)
@Restricted(NoExternalUse.class)
public class SshOverrideTransferDefaultsConfigurator extends DataBoundConfigurator<SshOverrideTransferDefaults> {

    public SshOverrideTransferDefaultsConfigurator() {
        super(SshOverrideTransferDefaults.class);
    }

    @Override
    protected SshOverrideTransferDefaults instance(final Mapping mapping, final ConfigurationContext context)
            throws ConfiguratorException {
        Mapping withDefaults =
                OmittedAttributes.withDefault(mapping, "execTimeout", SshTransferOptions.DEFAULT_EXEC_TIMEOUT);
        withDefaults = OmittedAttributes.withDefault(
                withDefaults, "patternSeparator", SshPluginDefaults.GLOBAL_DEFAULTS.getPatternSeparator());
        return super.instance(withDefaults, context);
    }
}
