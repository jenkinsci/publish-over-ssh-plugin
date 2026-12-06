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
import io.jenkins.plugins.casc.model.CNode;
import io.jenkins.plugins.casc.model.Mapping;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import jenkins.plugins.publish_over_ssh.BapSshHostConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;

/**
 * JCasC configurator for {@link BapSshHostConfiguration}. Hides attributes that are public API but must not be part
 * of the YAML model: {@code commonConfig} (injected by the plugin descriptor, would otherwise be exported under
 * every host) and the deprecated plaintext {@code proxyPassword} accessor pair (use {@code secretProxyPassword}).
 * Also gives an omitted {@code port} or {@code timeout} the same default as the UI, and rejects a host without a name.
 */
@Extension(optional = true)
@Restricted(NoExternalUse.class)
public class BapSshHostConfigurationConfigurator extends DataBoundConfigurator<BapSshHostConfiguration> {

    public BapSshHostConfigurationConfigurator() {
        super(BapSshHostConfiguration.class);
    }

    @Override
    protected Set<String> exclusions() {
        return new HashSet<>(Arrays.asList("commonConfig", "proxyPassword"));
    }

    /**
     * Gives an omitted {@code port} or {@code timeout} the UI default. Both are primitive constructor parameters, for
     * which JCasC otherwise supplies 0: an unusable port and no connection timeout.
     */
    @Override
    protected BapSshHostConfiguration instance(final Mapping mapping, final ConfigurationContext context)
            throws ConfiguratorException {
        Mapping withDefaults = OmittedAttributes.withDefault(mapping, "port", BapSshHostConfiguration.DEFAULT_PORT);
        withDefaults = OmittedAttributes.withDefault(withDefaults, "timeout", BapSshHostConfiguration.DEFAULT_TIMEOUT);
        return super.instance(withDefaults, context);
    }

    @Override
    public BapSshHostConfiguration configure(final CNode config, final ConfigurationContext context)
            throws ConfiguratorException {
        return requireName(super.configure(config, context));
    }

    /**
     * Validates the host in the dry run too. JCasC dry-runs a file before it applies any of it, and the inherited
     * {@code check} does not go through {@link #configure(CNode, ConfigurationContext)}. Without this override an
     * unnamed host would pass the dry run, and the apply would fail after JCasC had changed earlier sections.
     */
    @Override
    public BapSshHostConfiguration check(final CNode config, final ConfigurationContext context)
            throws ConfiguratorException {
        return requireName(super.check(config, context));
    }

    /**
     * Rejects a host without a name. The plugin descriptor sorts and looks hosts up by name, so a single unnamed host
     * would break the configuration pages and publishing for every host.
     */
    private BapSshHostConfiguration requireName(final BapSshHostConfiguration hostConfig)
            throws ConfiguratorException {
        if (StringUtils.isBlank(hostConfig.getName())) {
            throw new ConfiguratorException(this, "Every sshPublisher host configuration requires a name");
        }
        return hostConfig;
    }
}
