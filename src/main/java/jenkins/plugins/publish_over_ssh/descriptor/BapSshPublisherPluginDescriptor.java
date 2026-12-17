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

package jenkins.plugins.publish_over_ssh.descriptor;

import org.kohsuke.accmod.restrictions.suppressions.SuppressRestrictedWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import hudson.Extension;
import hudson.ExtensionPoint;
import hudson.init.InitMilestone;
import hudson.init.Initializer;
import hudson.util.Secret;
import jenkins.plugins.publish_over.BPHostConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.kohsuke.stapler.StaplerRequest2;
import org.kohsuke.stapler.StaplerResponse2;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import hudson.Util;
import hudson.model.AbstractProject;
import hudson.model.TaskListener;
import hudson.tasks.BuildStepDescriptor;
import hudson.tasks.Publisher;
import hudson.util.CopyOnWriteList;
import hudson.util.FormValidation;
import jenkins.model.Jenkins;
import jenkins.plugins.publish_over.BPBuildInfo;
import jenkins.plugins.publish_over.BPInstanceConfig;
import jenkins.plugins.publish_over.BPPlugin;
import jenkins.plugins.publish_over.BPPluginDescriptor;
import jenkins.plugins.publish_over_ssh.BapSshCommonConfiguration;
import jenkins.plugins.publish_over_ssh.BapSshHostConfiguration;
import jenkins.plugins.publish_over_ssh.BapSshPublisherPlugin;
import jenkins.plugins.publish_over_ssh.BapSshSftpSetupException;
import jenkins.plugins.publish_over_ssh.Messages;
import jenkins.plugins.publish_over_ssh.options.SshDefaults;
import jenkins.plugins.publish_over_ssh.options.SshPluginDefaults;
import net.sf.json.JSONObject;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.interceptor.RequirePOST;

@SuppressWarnings("PMD.TooManyMethods")
public class BapSshPublisherPluginDescriptor extends BuildStepDescriptor<Publisher> {

    /** null - prevent complaints from xstream */
    @SuppressFBWarnings(value = "URF_UNREAD_FIELD")
    private transient BPPluginDescriptor.BPDescriptorMessages msg;
    /** null - prevent complaints from xstream */
    @SuppressFBWarnings(value = "URF_UNREAD_FIELD")
    private transient Class commonConfigClass;
    /** null - prevent complaints from xstream */
    @SuppressFBWarnings(value = "URF_UNREAD_FIELD")
    private transient Class hostConfigClass;
    private final CopyOnWriteList<BapSshHostConfiguration> hostConfigurations = new CopyOnWriteList<>();
    private BapSshCommonConfiguration commonConfig;
    private SshDefaults defaults;

    public BapSshPublisherPluginDescriptor() {
        super(BapSshPublisherPlugin.class);
        load();
        synchronizeCommonConfiguration();
        if (defaults == null)
            defaults = new SshPluginDefaults();
    }

    public BapSshCommonConfiguration getCommonConfig() { return commonConfig; }

    @DataBoundSetter
    public void setCommonConfig(final BapSshCommonConfiguration commonConfig) {
        this.commonConfig = commonConfig;
        // keep every host in sync, whatever order JCasC applies attributes in
        for (BapSshHostConfiguration hostConfig : hostConfigurations) {
            hostConfig.setCommonConfig(commonConfig);
        }
    }

    public SshDefaults getDefaults() {
        return defaults;
    }

    @DataBoundSetter
    public void setDefaults(final SshDefaults defaults) {
        this.defaults = defaults == null ? new SshPluginDefaults() : defaults;
    }

    @Override
    public String getDisplayName() {
        return Messages.descriptor_displayName();
    }

    public boolean isApplicable(final Class<? extends AbstractProject> aClass) {
        return !BPPlugin.PROMOTION_JOB_TYPE.equals(aClass.getCanonicalName());
    }

    public List<BapSshHostConfiguration> getHostConfigurations() {
        List<BapSshHostConfiguration> retVal = new ArrayList<>();

        for (BapSshHostConfiguration current : hostConfigurations.getView()) {
            retVal.add(current);
        }

        Collections.sort(retVal, Comparator.comparing(BPHostConfiguration::getName));

        return retVal;
    }

    public BapSshHostConfiguration getConfiguration(final String name) {
        for (BapSshHostConfiguration configuration : hostConfigurations) {
            if (configuration.getName().equals(name)) {
                return configuration;
            }
        }
        return null;
    }

    /**
     * Replaces the whole list of host configurations. The current common configuration is injected into every host.
     *
     * @param hostConfigurations the new list of host configurations.
     */
    @DataBoundSetter
    public void setHostConfigurations(final List<BapSshHostConfiguration> hostConfigurations) {
        final List<BapSshHostConfiguration> newConfigurations =
                hostConfigurations == null ? new ArrayList<>() : new ArrayList<>(hostConfigurations);
        ensureCommonConfig();
        for (BapSshHostConfiguration hostConfig : newConfigurations) {
            hostConfig.setCommonConfig(commonConfig);
        }
        this.hostConfigurations.replaceBy(newConfigurations);
    }

    /**
     * Creates an empty common configuration if none has been set yet, as on a controller where the plugin was never
     * configured. A host that does not override the key reads its credentials from the common configuration, so a
     * host must never be given {@code null}.
     */
    private void ensureCommonConfig() {
        if (commonConfig == null) {
            setCommonConfig(new BapSshCommonConfiguration("", "", "", false));
        }
    }

    /**
     * Add a Host Configuration to the list of configurations.
     *
     * @param configuration Host Configuration to add. The common configuration will be automatically set.
     */
    public void addHostConfiguration(final BapSshHostConfiguration configuration) {
        ensureCommonConfig();
        configuration.setCommonConfig(commonConfig);
        hostConfigurations.add(configuration);
    }

    /**
     * Removes the given named Host Configuration from the list of configurations.
     *
     * @param name The Name of the Host Configuration to remove.
     */
    public void removeHostConfiguration(final String name) {
        BapSshHostConfiguration configuration = getConfiguration(name);
        if (configuration != null) {
            hostConfigurations.remove(configuration);
        }
    }

    @Override
    public boolean configure(final StaplerRequest2 request, final JSONObject formData) {
        setCommonConfig(request.bindJSON(BapSshCommonConfiguration.class, formData.getJSONObject("commonConfig")));
        setHostConfigurations(request.bindJSONToList(BapSshHostConfiguration.class, formData.get("instance")));
        if (isEnableOverrideDefaults())
            setDefaults(request.bindJSON(SshDefaults.class, formData.getJSONObject("defaults")));
        save();
        return true;
    }

    public boolean canSetMasterNodeName() {
        return false;
    }

    public String getDefaultMasterNodeName() {
        return BPInstanceConfig.DEFAULT_MASTER_NODE_NAME;
    }

    public boolean isEnableOverrideDefaults() {
        return true;
    }

    public BapSshPublisherDescriptor getPublisherDescriptor() {
        return Jenkins.getActiveInstance().getDescriptorByType(BapSshPublisherDescriptor.class);
    }

    public BapSshHostConfigurationDescriptor getHostConfigurationDescriptor() {
        return Jenkins.getActiveInstance().getDescriptorByType(BapSshHostConfigurationDescriptor.class);
    }

    public SshPluginDefaults.SshPluginDefaultsDescriptor getPluginDefaultsDescriptor() {
        return Jenkins.getActiveInstance().getDescriptorByType(SshPluginDefaults.SshPluginDefaultsDescriptor.class);
    }

    @SuppressRestrictedWarnings(jenkins.plugins.publish_over.view_defaults.BPInstanceConfig.Messages.class)
    public jenkins.plugins.publish_over.view_defaults.BPInstanceConfig.Messages getCommonFieldNames() {
        return new jenkins.plugins.publish_over.view_defaults.BPInstanceConfig.Messages();
    }

    @SuppressRestrictedWarnings(jenkins.plugins.publish_over.view_defaults.manage_jenkins.Messages.class)
    public jenkins.plugins.publish_over.view_defaults.manage_jenkins.Messages getCommonManageMessages() {
        return new jenkins.plugins.publish_over.view_defaults.manage_jenkins.Messages();
    }

    @RequirePOST
    public FormValidation doTestConnection(final StaplerRequest2 request, final StaplerResponse2 response) {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        final BapSshHostConfiguration hostConfig = request.bindParameters(BapSshHostConfiguration.class, "");
        hostConfig.setCommonConfig(request.bindParameters(BapSshCommonConfiguration.class, "common."));
        return validateConnection(hostConfig, createDummyBuildInfo());
    }

    public static FormValidation validateConnection(BapSshHostConfiguration hostConfig, BPBuildInfo buildInfo) {
        try {
            hostConfig.createClient(buildInfo).disconnect();
            return FormValidation.ok(Messages.descriptor_testConnection_ok());
        } catch (BapSshSftpSetupException sse) {
            return connectionError(Messages.descriptor_testConnection_sftpError(), sse);
        } catch (Exception e) {
            return connectionError(Messages.descriptor_testConnection_error(), e);
        }
    }

    private static FormValidation connectionError(final String description, final Exception exception) {
        return FormValidation.errorWithMarkup("<p>"
                + description + "</p><p><pre>"
                + Util.escape(exception.getClass().getCanonicalName() + ": " + exception.getLocalizedMessage())
                + "</pre></p>");
    }

    public static BPBuildInfo createDummyBuildInfo() {
        return new BPBuildInfo(
            TaskListener.NULL,
            "",
            Jenkins.getActiveInstance().getRootPath(),
            null,
            null
        );
    }

    public Object readResolve() {
        // nuke the legacy config
        msg = null;
        commonConfigClass = null;
        hostConfigClass = null;
        synchronizeCommonConfiguration();
        if (defaults == null)
            defaults = new SshPluginDefaults();
        return this;
    }

    private void synchronizeCommonConfiguration() {
        for (BapSshHostConfiguration hostConfiguration : hostConfigurations) {
            hostConfiguration.setCommonConfig(commonConfig);
        }
    }

}
