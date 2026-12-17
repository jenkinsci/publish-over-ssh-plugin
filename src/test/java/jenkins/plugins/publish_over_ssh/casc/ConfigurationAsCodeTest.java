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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.util.Secret;
import io.jenkins.plugins.casc.ConfigurationAsCode;
import io.jenkins.plugins.casc.ConfigurationContext;
import io.jenkins.plugins.casc.Configurator;
import io.jenkins.plugins.casc.ConfiguratorException;
import io.jenkins.plugins.casc.ConfiguratorRegistry;
import io.jenkins.plugins.casc.misc.ConfiguredWithCode;
import io.jenkins.plugins.casc.misc.JenkinsConfiguredWithCodeRule;
import io.jenkins.plugins.casc.misc.junit.jupiter.WithJenkinsConfiguredWithCode;
import io.jenkins.plugins.casc.model.Mapping;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jenkins.plugins.publish_over_ssh.BapSshCommonConfiguration;
import jenkins.plugins.publish_over_ssh.BapSshHostConfiguration;
import jenkins.plugins.publish_over_ssh.BapSshPublisherPlugin;
import jenkins.plugins.publish_over_ssh.descriptor.BapSshPublisherPluginDescriptor;
import jenkins.plugins.publish_over_ssh.options.SshOverrideDefaults;
import jenkins.plugins.publish_over_ssh.options.SshOverrideTransferDefaults;
import jenkins.plugins.publish_over_ssh.options.SshPluginDefaults;
import jenkins.plugins.publish_over_ssh.options.SshTransferOptions;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;

@WithJenkinsConfiguredWithCode
class ConfigurationAsCodeTest {

    @Test
    @ConfiguredWithCode("configuration-as-code.yml")
    void shouldImportFullSystemConfiguration(JenkinsConfiguredWithCodeRule rule) {
        assertFullConfiguration(rule);
    }

    @Test
    @ConfiguredWithCode("minimal.yml")
    void shouldImportMinimalConfigurationWithPluginDefaults(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        assertEquals(1, d.getHostConfigurations().size());
        BapSshHostConfiguration host = d.getHostConfigurations().get(0);
        assertEquals("only-host", host.getName());
        assertInstanceOf(SshPluginDefaults.class, d.getDefaults());

        // omitted port and timeout take the UI defaults, not the 0 that JCasC supplies for a missing primitive
        assertEquals(BapSshHostConfiguration.DEFAULT_PORT, host.getPort());
        assertEquals(BapSshHostConfiguration.DEFAULT_TIMEOUT, host.getTimeout());
        // hosts-only YAML on a fresh controller still gives every host a common configuration to read its key from
        assertNotNull(d.getCommonConfig());
        assertSame(d.getCommonConfig(), host.getCommonConfig());
        // an omitted proxy password is an empty Secret, as it is when the host is saved from the UI
        assertEquals("", host.getSecretProxyPassword().getPlainText());
        assertDoesNotThrow(host::hashCode);
    }

    @Test
    @ConfiguredWithCode("partial.yml")
    void shouldKeepExplicitZeroTimeout(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        BapSshHostConfiguration host = d.getConfiguration("no-timeout-host");
        assertEquals(2222, host.getPort());
        assertEquals(0, host.getTimeout());
    }

    @Test
    @ConfiguredWithCode("partial.yml")
    void shouldFallBackToPluginDefaultsForOmittedOverrideGroups(JenkinsConfiguredWithCodeRule rule) throws Exception {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        SshOverrideDefaults defaults = assertInstanceOf(SshOverrideDefaults.class, d.getDefaults());

        // the four omitted groups serve the plugin defaults to the job configuration forms
        SshPluginDefaults pluginDefaults = new SshPluginDefaults();
        assertSame(pluginDefaults.getInstanceConfig(), defaults.getInstanceConfig());
        assertSame(pluginDefaults.getParamPublish(), defaults.getParamPublish());
        assertSame(pluginDefaults.getPublisher(), defaults.getPublisher());
        assertSame(pluginDefaults.getPublisherLabel(), defaults.getPublisherLabel());

        // the fallback is not written back: only the groups that were set are exported
        String exported = rule.exportToString(true);
        assertTrue(exported.contains("overrideRetry:"));
        assertTrue(exported.contains("overrideTransfer:"));
        assertFalse(exported.contains("overrideInstanceConfig:"));
        assertFalse(exported.contains("overrideParamPublish:"));
        assertFalse(exported.contains("overridePublisher:"));
        assertFalse(exported.contains("overridePublisherLabel:"));
    }

    @Test
    @ConfiguredWithCode("retry-only.yml")
    void shouldServePluginDefaultsToJobFormsWhenOnlyRetryIsOverridden(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        SshOverrideDefaults defaults = assertInstanceOf(SshOverrideDefaults.class, d.getDefaults());
        SshPluginDefaults pluginDefaults = new SshPluginDefaults();

        assertEquals(4, defaults.getRetry().getRetries());

        // the five omitted groups stay unset, so they are not exported
        assertNull(defaults.getOverrideInstanceConfig());
        assertNull(defaults.getOverrideParamPublish());
        assertNull(defaults.getOverridePublisher());
        assertNull(defaults.getOverridePublisherLabel());
        assertNull(defaults.getOverrideTransfer());

        // the job configuration forms read these getters, for example defaults.transfer.execTimeout
        assertSame(pluginDefaults.getInstanceConfig(), defaults.getInstanceConfig());
        assertSame(pluginDefaults.getParamPublish(), defaults.getParamPublish());
        assertSame(pluginDefaults.getPublisher(), defaults.getPublisher());
        assertSame(pluginDefaults.getPublisherLabel(), defaults.getPublisherLabel());
        assertSame(pluginDefaults.getTransfer(), defaults.getTransfer());
        assertEquals(SshTransferOptions.DEFAULT_EXEC_TIMEOUT, defaults.getTransfer().getExecTimeout());
        assertEquals(pluginDefaults.getTransfer().getPatternSeparator(), defaults.getTransfer().getPatternSeparator());
    }

    @Test
    @ConfiguredWithCode("partial.yml")
    void shouldFallBackToPluginDefaultsForOmittedFieldsOfAnOverrideGroup(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        SshOverrideDefaults defaults = assertInstanceOf(SshOverrideDefaults.class, d.getDefaults());
        SshPluginDefaults pluginDefaults = new SshPluginDefaults();

        // the fields set in the YAML are used as given
        assertEquals(4, defaults.getRetry().getRetries());
        assertEquals("target/*.jar", defaults.getTransfer().getSourceFiles());

        // the omitted fields whose plugin default is not 0 or null keep that default
        assertEquals(pluginDefaults.getRetry().getRetryDelay(), defaults.getRetry().getRetryDelay());
        assertEquals(SshTransferOptions.DEFAULT_EXEC_TIMEOUT, defaults.getTransfer().getExecTimeout());
        assertEquals(pluginDefaults.getTransfer().getPatternSeparator(), defaults.getTransfer().getPatternSeparator());
    }

    @Test
    @ConfiguredWithCode("minimal.yml")
    void shouldRejectHostWithoutNameBeforeApplyingAnything(JenkinsConfiguredWithCodeRule rule) throws Exception {
        String systemMessage = rule.jenkins.getSystemMessage();
        Path file = Files.createTempFile(rule.jenkins.getRootDir().toPath(), "ssh-casc-unnamed-", ".yml");
        Files.writeString(file, String.join("\n",
                "jenkins:",
                "  systemMessage: \"applied before sshPublisher\"",
                "unclassified:",
                "  sshPublisher:",
                "    hostConfigurations:",
                "      - hostname: \"unnamed.example.test\"",
                "        username: \"jenkins\"",
                ""));

        ConfiguratorException rejected = assertThrows(
                ConfiguratorException.class, () -> ConfigurationAsCode.get().configure(file.toString()));
        assertTrue(ExceptionUtils.getRootCauseMessage(rejected).contains("requires a name"));

        // the dry run before every apply rejects the file, so JCasC does not apply the section before sshPublisher
        assertEquals(systemMessage, rule.jenkins.getSystemMessage());
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        assertEquals(1, d.getHostConfigurations().size());
        assertEquals("only-host", d.getHostConfigurations().get(0).getName());
    }

    @Test
    @ConfiguredWithCode("minimal.yml")
    void shouldRejectHostWithoutNameInDryRun(JenkinsConfiguredWithCodeRule rule) {
        ConfigurationContext context = new ConfigurationContext(ConfiguratorRegistry.get());
        Configurator<BapSshHostConfiguration> configurator = context.lookupOrFail(BapSshHostConfiguration.class);
        Mapping unnamed = new Mapping();
        unnamed.put("hostname", "unnamed.example.test");
        Mapping blank = new Mapping();
        blank.put("name", "  ");
        blank.put("hostname", "blank.example.test");
        Mapping named = new Mapping();
        named.put("name", "named-host");
        named.put("hostname", "named.example.test");

        assertTrue(assertThrows(ConfiguratorException.class, () -> configurator.check(unnamed, context))
                .getMessage().contains("requires a name"));
        assertTrue(assertThrows(ConfiguratorException.class, () -> configurator.check(blank, context))
                .getMessage().contains("requires a name"));
        assertDoesNotThrow(() -> configurator.check(named, context));
    }

    @Test
    @ConfiguredWithCode("configuration-as-code.yml")
    void shouldExportWithoutPlaintextSecretsAndReapply(JenkinsConfiguredWithCodeRule rule) throws Exception {
        String exported = rule.exportToString(true);

        assertTrue(exported.contains("sshPublisher:"));
        assertTrue(exported.contains("hostConfigurations:"));
        assertTrue(exported.contains("overrideDefaults:"));
        assertTrue(exported.contains("useAgentForwarding: true"));
        // secrets never appear in plain text
        assertFalse(exported.contains("common-passphrase"));
        assertFalse(exported.contains("host-passphrase"));
        assertFalse(exported.contains("proxy-secret"));
        // excluded attributes never appear
        assertFalse(exported.contains("proxyPassword:"));
        assertEquals(1, StringUtils.countMatches(exported, "commonConfig:")); // only under sshPublisher, not per host

        // wipe, then re-apply the export
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        d.setHostConfigurations(List.of());
        d.setCommonConfig(new BapSshCommonConfiguration("", "", "", true));
        d.setDefaults(new SshPluginDefaults());

        Path file = Files.createTempFile(rule.jenkins.getRootDir().toPath(), "ssh-casc-", ".yml");
        Files.writeString(file, exported);
        ConfigurationAsCode.get().configure(file.toString());

        assertFullConfiguration(rule);
    }

    @Test
    @ConfiguredWithCode("minimal.yml")
    void commonConfigIsInjectedRegardlessOfSetterOrder(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);
        BapSshCommonConfiguration common = new BapSshCommonConfiguration("pw", "", "/k", false);
        d.setCommonConfig(common); // after hosts were already set by the fixture
        assertSame(common, d.getHostConfigurations().get(0).getCommonConfig());

        BapSshHostConfiguration extra = new BapSshHostConfiguration();
        extra.setName("extra");
        d.setHostConfigurations(List.of(extra)); // after common was already set
        assertSame(common, d.getConfiguration("extra").getCommonConfig());
    }

    private static void assertFullConfiguration(JenkinsConfiguredWithCodeRule rule) {
        BapSshPublisherPluginDescriptor d = rule.jenkins.getDescriptorByType(BapSshPublisherPlugin.Descriptor.class);

        BapSshCommonConfiguration common = d.getCommonConfig();
        assertEquals("common-passphrase", Secret.toString(Secret.decrypt(common.getEncryptedPassphrase())));
        assertTrue(common.getKey().contains("synthetic-test-key-not-real"));
        assertFalse(common.isDisableAllExec());

        List<BapSshHostConfiguration> hosts = d.getHostConfigurations(); // sorted by name
        assertEquals(2, hosts.size());

        BapSshHostConfiguration keyHost = d.getConfiguration("key-host");
        assertEquals("key.example.test", keyHost.getHostname());
        assertEquals("deploy", keyHost.getUsername());
        assertEquals("/srv/app", keyHost.getRemoteRootDir());
        assertEquals(2222, keyHost.getPort());
        assertEquals(60000, keyHost.getTimeout());
        assertEquals("bastion.example.test", keyHost.getJumpHost());
        assertEquals(32, keyHost.getSftpPipelineDepth());
        assertTrue(keyHost.isDisableExec());
        assertTrue(keyHost.isAvoidSameFileUploads());
        assertTrue(keyHost.isOverrideKey());
        assertEquals("host-passphrase", Secret.toString(Secret.decrypt(keyHost.getEncryptedPassword())));
        assertEquals("/var/lib/jenkins/.ssh/id_deploy", keyHost.getKeyPath());
        assertSame(common, keyHost.getCommonConfig());

        BapSshHostConfiguration proxyHost = d.getConfiguration("proxy-host");
        assertEquals("socks5", proxyHost.getProxyType());
        assertEquals("proxy.internal.test", proxyHost.getProxyHost());
        assertEquals(1080, proxyHost.getProxyPort());
        assertEquals("proxyuser", proxyHost.getProxyUser());
        assertEquals("proxy-secret", proxyHost.getSecretProxyPassword().getPlainText());
        assertSame(common, proxyHost.getCommonConfig());

        SshOverrideDefaults defaults = assertInstanceOf(SshOverrideDefaults.class, d.getDefaults());
        assertTrue(defaults.getOverrideInstanceConfig().isAlwaysPublishFromMaster());
        assertTrue(defaults.getOverrideInstanceConfig().isContinueOnError());
        assertTrue(defaults.getOverrideInstanceConfig().isFailOnError());
        assertEquals("SSH_PUBLISH", defaults.getOverrideParamPublish().getParameterName());
        assertEquals("key-host", defaults.getOverridePublisher().getConfigName());
        assertTrue(defaults.getOverridePublisher().isUseWorkspaceInPromotion());
        assertTrue(defaults.getOverridePublisher().isUsePromotionTimestamp());
        assertTrue(defaults.getOverridePublisher().isVerbose());
        assertEquals("release", defaults.getOverridePublisherLabel().getLabel());
        assertEquals(4, defaults.getOverrideRetry().getRetries());
        assertEquals(15000, defaults.getOverrideRetry().getRetryDelay());

        SshOverrideTransferDefaults t = defaults.getOverrideTransfer();
        assertEquals("target/*.jar", t.getSourceFiles());
        assertEquals("target/*-sources.jar", t.getExcludes());
        assertEquals("target", t.getRemovePrefix());
        assertEquals("builds", t.getRemoteDirectory());
        assertTrue(t.isFlatten());
        assertTrue(t.isRemoteDirectorySDF());
        assertTrue(t.isCleanRemote());
        assertEquals("sudo systemctl restart app", t.getExecCommand());
        assertEquals(90000, t.getExecTimeout());
        assertTrue(t.isUsePty());
        assertTrue(t.isUseAgentForwarding());
        assertTrue(t.isKeepFilePermissions());
        assertTrue(t.isNoDefaultExcludes());
        assertTrue(t.isMakeEmptyDirs());
        assertEquals("[, ]+", t.getPatternSeparator());
    }
}
