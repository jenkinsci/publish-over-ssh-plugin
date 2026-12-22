package jenkins.plugins.publish_over_ssh.options;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import jenkins.plugins.publish_over_ssh.descriptor.BapSshPublisherPluginDescriptor;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class SshOverridePublisherDefaultsTest {

    @Test
    void savedDefaultsHoldNoJenkinsInstanceAndLoadAgain(JenkinsRule j) throws Exception {
        final BapSshPublisherPluginDescriptor descriptor = new BapSshPublisherPluginDescriptor();
        descriptor.setDefaults(new SshOverrideDefaults(
                null, null, new SshOverridePublisherDefaults("server", false, false, true), null, null, null));
        descriptor.save();

        final Path file = j.jenkins.getRootDir().toPath().resolve(descriptor.getId() + ".xml");
        assertFalse(Files.readString(file).contains("hudson.model.Hudson"));
        assertLoads();
    }

    @Test
    void loadsAConfigurationSavedWithTheJenkinsInstance(JenkinsRule j) throws Exception {
        final BapSshPublisherPluginDescriptor descriptor = new BapSshPublisherPluginDescriptor();
        descriptor.setDefaults(new SshOverrideDefaults(
                null, null, new SshOverridePublisherDefaults("server", false, false, true), null, null, null));
        descriptor.save();

        final Path file = j.jenkins.getRootDir().toPath().resolve(descriptor.getId() + ".xml");
        final String saved = Files.readString(file).replaceAll("(?s)\\s*<j[ />].*?(</j>|/>)", "");
        Files.writeString(file, saved.replace("</overridePublisher>",
                "<j class=\"hudson.model.Hudson\" resolves-to=\"jenkins.model.Jenkins$Replacer\"/></overridePublisher>"));
        assertLoads();
    }

    private static void assertLoads() {
        final SshDefaults defaults = new BapSshPublisherPluginDescriptor().getDefaults();
        assertInstanceOf(SshOverrideDefaults.class, defaults);
        assertEquals("server", defaults.getPublisher().getConfigName());
        assertNotNull(((SshOverrideDefaults) defaults).getOverridePublisher().getDescriptor());
    }
}
