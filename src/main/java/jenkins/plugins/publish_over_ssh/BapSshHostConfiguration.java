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

package jenkins.plugins.publish_over_ssh;

import com.jcraft.jsch.*;
import hudson.Util;
import hudson.model.Describable;

import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Properties;

import hudson.util.Secret;
import jenkins.model.Jenkins;
import jenkins.plugins.publish_over.*;
import jenkins.plugins.publish_over_ssh.descriptor.BapSshHostConfigurationDescriptor;
import org.apache.commons.text.StringEscapeUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.DataBoundSetter;

@SuppressWarnings("PMD.TooManyMethods")
public class BapSshHostConfiguration extends BPHostConfiguration<BapSshClient, BapSshCommonConfiguration> implements Describable<BapSshHostConfiguration> {

    static final String LOCALHOST = "127.0.0.1";
    private static final long serialVersionUID = 1L;
    public static final int DEFAULT_PORT = 22;
    public static final int DEFAULT_TIMEOUT = 300000;
    public static final String CONFIG_KEY_PREFERRED_AUTHENTICATIONS = "PreferredAuthentications";
    private static final Log LOG = LogFactory.getLog(BapSshHostConfiguration.class);
    private static final String EFFECTIVE_DISABLE_EXEC_CONTEXT_KEY =
            BapSshHostConfiguration.class.getName() + ".effectiveDisableExec";
    public static final String DEFAULT_JUMP_HOST = "";
    public static final String HTTP_PROXY_TYPE = "http";
    public static final String SOCKS_4_PROXY_TYPE = "socks4";
    public static final String SOCKS_5_PROXY_TYPE = "socks5";

    public static final boolean DEFAULT_AVOID_SAME_FILES_UPLOAD = false;
    public static final int DEFAULT_SFTP_PIPELINE_DEPTH = 64;

    private int timeout;
    private boolean overrideKey;
    private boolean disableExec;

    private final BapSshKeyInfo keyInfo;
    private BapSshCommonConfiguration compatibleCommonConfig;
    private String jumpHost;

    private String proxyType;
    private String proxyHost;
    private int proxyPort;
    private String proxyUser;

    @Deprecated
    private String proxyPassword;
    private Secret secretProxyPassword;

    private boolean avoidSameFileUploads;
    private int sftpPipelineDepth;

    public BapSshHostConfiguration() {
        // use this constructor instead of the default w/o parameters because there is some
        // business logic in there...
        super(null, null, null, null, null, 0);
        this.keyInfo = new BapSshKeyInfo(null, null, null);
    }

    // CSOFF: ParameterNumberCheck
    @SuppressWarnings("PMD.ExcessiveParameterList") // DBC for you!
    @DataBoundConstructor
    public BapSshHostConfiguration(final String name, final String hostname, final String username, final String encryptedPassword,
                                   final String remoteRootDir, final int port, final int timeout, final boolean overrideKey, final String keyPath,
                                   final String key, final boolean disableExec, final boolean avoidSameFileUploads,
                                   final String proxyHost, final int proxyPort, final String proxyUser, final Secret secretProxyPassword, final String proxyType) {
        // CSON: ParameterNumberCheck
        super(name, hostname, username, null, remoteRootDir, port);
        this.timeout = timeout;
        this.overrideKey = overrideKey;
        this.keyInfo = new BapSshKeyInfo(encryptedPassword, key, keyPath);
        this.disableExec = disableExec;
        this.avoidSameFileUploads = avoidSameFileUploads;
        this.proxyHost = proxyHost;
        this.proxyPort = proxyPort;
        this.proxyUser = proxyUser;
        this.proxyType = proxyType;
        // JCasC passes null when the YAML omits the attribute; the proxy and hashCode code expect a Secret
        this.secretProxyPassword = secretProxyPassword == null ? Secret.fromString("") : secretProxyPassword;
    }

    /**
     * @deprecated use {@link #BapSshHostConfiguration(String, String, String, String, String, int, int, boolean, String,
     * String, boolean, boolean, String, int, String, Secret, String)}
     */
    // CSOFF: ParameterNumberCheck
    @Deprecated
    @SuppressWarnings("PMD.ExcessiveParameterList")
    public BapSshHostConfiguration(final String name, final String hostname, final String username, final String encryptedPassword,
                                   final String remoteRootDir, final int port, final int timeout, final boolean overrideKey, final String keyPath,
                                   final String key, final boolean disableExec, final boolean avoidSameFileUploads,
                                   final String proxyHost, final int proxyPort, final String proxyUser, final String secretProxyPassword, final String proxyType) {
        // CSON: ParameterNumberCheck
        this(name, hostname, username, encryptedPassword, remoteRootDir, port, timeout, overrideKey, keyPath, key, disableExec,
                avoidSameFileUploads, proxyHost, proxyPort, proxyUser, Secret.fromString(secretProxyPassword), proxyType);
    }

    @DataBoundSetter
    public void setJumpHost(final String jumpHost) {
        this.jumpHost = jumpHost;
    }

    public String getJumpHost() {
        return jumpHost;
    }

    public String getName() {
        return StringEscapeUtils.unescapeEcmaScript(super.getName());
    }

    @DataBoundSetter
    @Override
    public void setHostname(String hostname) {
        super.setHostname(hostname);
    }

    @DataBoundSetter
    @Override
    public void setRemoteRootDir(String remoteRootDir) {
        super.setRemoteRootDir(remoteRootDir);
    }

    @DataBoundSetter
    @Override
    public void setPort(int port) {
        super.setPort(port);
    }

    public int getTimeout() {
        return timeout;
    }

    @DataBoundSetter
    public void setTimeout(final int timeout) {
        this.timeout = timeout;
    }

    @Override
    protected final String getPassword() {
        return keyInfo.getPassphrase();
    }

    @Override
    public final void setPassword(final String password) {
        keyInfo.setPassphrase(password);
    }

    @Override
    public final String getEncryptedPassword() {
        return keyInfo.getEncryptedPassphrase();
    }

    @DataBoundSetter
    public void setEncryptedPassword(final String encryptedPassword) {
        this.keyInfo.setPassphrase(encryptedPassword);
    }

    public String getKeyPath() { return keyInfo.getKeyPath(); }

    @DataBoundSetter
    public void setKeyPath(final String keyPath) { keyInfo.setKeyPath(keyPath); }

    public String getKey() { return keyInfo.getKey(); }

    @DataBoundSetter
    public void setKey(final String key) { keyInfo.setKey(key); }

    public boolean isOverrideKey() { return overrideKey; }

    @DataBoundSetter
    public void setOverrideKey(final boolean overrideKey) { this.overrideKey = overrideKey; }

    public boolean isDisableExec() { return disableExec; }

    @DataBoundSetter
    public void setDisableExec(final boolean disableExec) { this.disableExec = disableExec; }

    public String getProxyType() { return proxyType; }

    public String getProxyHost() {return proxyHost; }

    public int getProxyPort() { return proxyPort; }

    public String getProxyUser() { return proxyUser; }

    /**
     * @deprecated use {@link #getSecretProxyPassword()}
     */
    @Deprecated
    public String getProxyPassword() {
        return Secret.toString(this.secretProxyPassword);
    }

    public Secret getSecretProxyPassword() {
        return this.secretProxyPassword;
    }

    @DataBoundSetter
    public void setProxyType(String proxyType) {
        this.proxyType = proxyType;
    }

    @DataBoundSetter
    public void setProxyHost(String proxyHost) {
        this.proxyHost = proxyHost;
    }

    @DataBoundSetter
    public void setProxyPort(int proxyPort) {
        this.proxyPort = proxyPort;
    }

    @DataBoundSetter
    public void setProxyUser(String proxyUser) {
        this.proxyUser = proxyUser;
    }

    /**
     * @deprecated use {@link #setSecretProxyPassword(Secret)}
     */
    @Deprecated
    public void setProxyPassword(String proxyPassword) {
        this.secretProxyPassword = Secret.fromString(proxyPassword);
    }

    @DataBoundSetter
    public void setSecretProxyPassword(Secret secretProxyPassword) {
        this.secretProxyPassword = secretProxyPassword;
    }

    public boolean isAvoidSameFileUploads() {
      return avoidSameFileUploads;
    }

    public int getSftpPipelineDepth() {
        return sftpPipelineDepth;
    }

    @DataBoundSetter
    public void setSftpPipelineDepth(final int sftpPipelineDepth) {
        this.sftpPipelineDepth = sftpPipelineDepth;
    }

    // publish-over changed the erased signature of these accessors, so keep a concrete bridge for mixed versions.
    @Override
    public BapSshCommonConfiguration getCommonConfig() {
        return compatibleCommonConfig;
    }

    @Override
    public void setCommonConfig(final BapSshCommonConfiguration commonConfig) {
        compatibleCommonConfig = commonConfig;
        synchronizeInheritedCommonConfig(commonConfig);
    }

    private void synchronizeInheritedCommonConfig(final BapSshCommonConfiguration commonConfig) {
        try {
            final Field inheritedCommonConfig = BPHostConfiguration.class.getDeclaredField("commonConfig");
            inheritedCommonConfig.setAccessible(true);
            inheritedCommonConfig.set(this, commonConfig);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to synchronize the publish-over common configuration", exception);
        }
    }

    @Override
    public Object readResolve() {
        if(StringUtils.isNotEmpty(proxyPassword)) {
            this.secretProxyPassword = Secret.fromString(this.proxyPassword);
            this.proxyPassword = null;
        }
        return super.readResolve();
    }

    @Override
    public BapSshCommonConfiguration getCommonConfig() {
        return super.getCommonConfig();
    }

    @Override
    public void setCommonConfig(final BapSshCommonConfiguration commonConfig) {
        super.setCommonConfig(commonConfig);
    }

    public boolean isEffectiveDisableExec() {
        final BapSshCommonConfiguration commonConfig = getCommonConfig();
        return (commonConfig != null && commonConfig.isDisableAllExec()) || disableExec;
    }

    private BapSshKeyInfo getEffectiveKeyInfo(final BPBuildInfo buildInfo) {
        final BapSshCredentials publisherCredentials = getPublisherOverrideCredentials(buildInfo);
        if (publisherCredentials != null) return publisherCredentials;
        return overrideKey ? keyInfo : getCommonConfig();
    }

    void preloadAuthentication(final BPBuildInfo buildInfo, final BapSshPublisher publisher,
                               final BapSshCommonConfiguration commonConfiguration) {
        buildInfo.put(EFFECTIVE_DISABLE_EXEC_CONTEXT_KEY,
                disableExec || commonConfiguration != null && commonConfiguration.isDisableAllExec());
        final BapSshCredentials publisherCredentials = publisher.getSshCredentials();
        if (publisherCredentials != null) {
            publisherCredentials.preloadAuthentication(buildInfo);
            return;
        }
        final BapSshKeyInfo effectiveKeyInfo = overrideKey ? keyInfo : commonConfiguration;
        if (effectiveKeyInfo != null) {
            effectiveKeyInfo.preloadAuthentication(buildInfo);
        }
    }

    @Override
    public BapSshClient createClient(final BPBuildInfo buildInfo, final BapPublisher publisher) {
        if(publisher instanceof BapSshPublisher) {
            return createClient(buildInfo, ((BapSshPublisher) publisher).isSftpRequired());
        }
        throw new IllegalArgumentException("Invalid type passed to createClient");
    }

    @Override
    public BapSshClient createClient(final BPBuildInfo buildInfo) {
        return createClient(buildInfo, true);
    }

    public BapSshClient createClient(final BPBuildInfo buildInfo, final boolean connectSftp) {

        final JSch ssh = createJSch();
        String[] hosts = getHosts();
        Session session = createSession(buildInfo, ssh, hosts[0], getPort());
        configureAuthentication(buildInfo, ssh, session);
        final BapSshClient bapClient = new BapSshClient(
                buildInfo, session, isEffectiveDisableExec(buildInfo), isAvoidSameFileUploads());
        try {
            connect(buildInfo, session);
            for (int i = 1; i < hosts.length; i++) {
                int assignedPort = session.setPortForwardingL(0, hosts[i], getPort());
                session = createSession(buildInfo, ssh, LOCALHOST, assignedPort);
                bapClient.addSession(session);
                configureAuthentication(buildInfo, ssh, session);
                connect(buildInfo, session);
            }
            if (connectSftp)
                setupSftp(bapClient);
        } catch (IOException | JSchException | BapPublisherException e) {
            bapClient.disconnectQuietly();
            throw new BapPublisherException(Messages.exception_failedToCreateClient(e.getLocalizedMessage()), e);
        }
        return bapClient;
    }

    /**
     * create a list of hosts from the explicit stated target host and an optional list of jumphosts
     *
     * @return list of hosts
     */
    String[] getHosts() {
        return HostsHelper.getHosts(getHostnameTrimmed(), jumpHost);
    }

    static class HostsHelper {
        static String[] getHosts(String target, String jumpHosts) {
            ArrayList<String> hosts = new ArrayList<>();
            if (jumpHosts != null) {
                String[] jumpHostsList = jumpHosts.split("[ ;,]");
                for (String host : jumpHostsList) {
                    if (StringUtils.isNotBlank(host))
                        hosts.add(host);
                }
            }
            hosts.add(target);
            return hosts.toArray(new String[0]);
        }
    }

    private void configureAuthentication(final BPBuildInfo buildInfo, final JSch ssh, Session session) {
        if (BapSshKeyInfo.hasPreloadedAuthentication(buildInfo)) {
            configurePreloadedAuthentication(buildInfo, ssh, session);
            return;
        }
        final BapSshKeyInfo keyInfo = getEffectiveKeyInfo(buildInfo);
        final Properties sessionProperties = getSessionProperties();
        buildInfo.println(Messages.console_authentication(
                keyInfo.useKey() ? "publickey" : "password", keyInfo.getAuthenticationSource(buildInfo)));
        if (keyInfo.useKey()) {
            setKey(buildInfo, ssh, keyInfo);
            sessionProperties.put(CONFIG_KEY_PREFERRED_AUTHENTICATIONS, "publickey");
        } else {
            session.setPassword(Util.fixNull(keyInfo.getEffectivePassphrase(buildInfo)));
            sessionProperties.put(CONFIG_KEY_PREFERRED_AUTHENTICATIONS, "keyboard-interactive,password");
        }
        session.setConfig(sessionProperties);
    }

    private void configurePreloadedAuthentication(final BPBuildInfo buildInfo, final JSch ssh, final Session session) {
        final boolean useKey = BapSshKeyInfo.usePreloadedKey(buildInfo);
        buildInfo.println(Messages.console_authentication(
                useKey ? "publickey" : "password", BapSshKeyInfo.getPreloadedAuthenticationSource(buildInfo)));
        final Properties sessionProperties = getSessionProperties();
        if (useKey) {
            setKey(ssh, BapSshKeyInfo.getPreloadedKey(buildInfo),
                    BapSshKeyInfo.getPreloadedPassphrase(buildInfo));
            sessionProperties.put(CONFIG_KEY_PREFERRED_AUTHENTICATIONS, "publickey");
        } else {
            session.setPassword(Util.fixNull(BapSshKeyInfo.getPreloadedPassphrase(buildInfo)));
            sessionProperties.put(CONFIG_KEY_PREFERRED_AUTHENTICATIONS, "keyboard-interactive,password");
        }
        session.setConfig(sessionProperties);
    }

    private void setupSftp(final BapSshClient bapClient) throws IOException {
        final BPBuildInfo buildInfo = bapClient.getBuildInfo();
        final ChannelSftp sftp = openSftpChannel(buildInfo, bapClient.getSession());
        bapClient.setSftp(sftp);
        final int pipelineDepth = getSftpPipelineDepth() > 0 ? getSftpPipelineDepth() : DEFAULT_SFTP_PIPELINE_DEPTH;
        try {
            sftp.setBulkRequests(pipelineDepth);
            buildInfo.printIfVerbose(Messages.console_sftp_pipelineDepth(pipelineDepth));
        } catch (JSchException jse) {
            LOG.warn(Messages.console_sftp_pipelineDepth_failed(pipelineDepth, jse.getLocalizedMessage()), jse);
        }
        connectSftpChannel(buildInfo, sftp);
        changeToRootDirectory(bapClient);
        setRootDirectoryInClient(bapClient, sftp);
    }

    private void setKey(final BPBuildInfo buildInfo, final JSch ssh, final BapSshKeyInfo keyInfo) {
        setKey(ssh, keyInfo.getEffectiveKey(buildInfo), keyInfo.getEffectivePassphrase(buildInfo));
    }

    private void setKey(final JSch ssh, final byte[] key, final String passphrase) {
        try {
            ssh.addIdentity("TheKey", key, null, BapSshUtil.toBytes(passphrase));
        } catch (JSchException jsche) {
            throw new BapPublisherException(Messages.exception_addIdentity(jsche.getLocalizedMessage()), jsche);
        }
    }

    private boolean isEffectiveDisableExec(final BPBuildInfo buildInfo) {
        final Serializable preloadedDisableExec = buildInfo.get(EFFECTIVE_DISABLE_EXEC_CONTEXT_KEY);
        return preloadedDisableExec instanceof Boolean
                ? (Boolean) preloadedDisableExec
                : isEffectiveDisableExec();
    }

    private void setRootDirectoryInClient(final BapSshClient client, final ChannelSftp sftp) throws IOException {
        if (isDirectoryAbsolute(getRemoteRootDir())) {
            client.setAbsoluteRemoteRoot(getRemoteRootDir());
        } else {
            client.setAbsoluteRemoteRoot(getRootDirectoryFromPwd(client, sftp));
        }
    }

    private String getRootDirectoryFromPwd(final BapSshClient client, final ChannelSftp sftp) {
        final BPBuildInfo buildInfo = client.getBuildInfo();
        buildInfo.printIfVerbose(Messages.console_usingPwd());
        try {
            final String pwd = sftp.pwd();
            if (!isDirectoryAbsolute(pwd))
                throw new BapPublisherException(Messages.exception_pwdNotAbsolute(pwd));
            return pwd;
        } catch (SftpException sftpe) {
            final String message = Messages.exception_pwd(sftpe.getLocalizedMessage());
            LOG.warn(message, sftpe);
            throw new BapPublisherException(message); // NOPMD - it's in the log!
        }
    }

    private void connectSftpChannel(final BPBuildInfo buildInfo, final ChannelSftp channel) {
        buildInfo.printIfVerbose(Messages.console_sftp_connecting());
        try {
            channel.connect(getTimeout());
        } catch (JSchException jse) {
            final String message = Messages.exception_sftp_connect(jse.getLocalizedMessage());
            LOG.warn(message, jse);
            throw new BapSshSftpSetupException(message); // NOPMD - it's in the log!
        }
        buildInfo.printIfVerbose(Messages.console_sftp_connected());
    }

    private ChannelSftp openSftpChannel(final BPBuildInfo buildInfo, final Session session) {
        buildInfo.printIfVerbose(Messages.console_sftp_opening());
        final ChannelSftp sftp;
        try {
            sftp = (ChannelSftp) session.openChannel("sftp");
        } catch (JSchException jse) {
            final String message = Messages.exception_sftp_open(jse.getLocalizedMessage());
            LOG.warn(message, jse);
            throw new BapSshSftpSetupException(message); // NOPMD - it's in the log!
        }
        buildInfo.printIfVerbose(Messages.console_sftp_opened());
        return sftp;
    }

    private Properties getSessionProperties() {
        final Properties props = new Properties();
        props.put("StrictHostKeyChecking", "no");
        return props;
    }

    private void connect(final BPBuildInfo buildInfo, final Session session) {
        buildInfo.printIfVerbose(Messages.console_session_connecting());
        try {
            session.connect(getTimeout());
        } catch (JSchException jse) {
            final String message = Messages.exception_session_connect(getName(), jse.getLocalizedMessage());
            LOG.warn(message, jse);
            throw new BapPublisherException(message); // NOPMD - it's in the log!
        }
        buildInfo.printIfVerbose(Messages.console_session_connected());
    }

    private Session createSession(final BPBuildInfo buildInfo, final JSch ssh, String hostname, int port) {
        final BapSshCredentials overrideCreds = getPublisherOverrideCredentials(buildInfo);
        final String username = overrideCreds == null ? getUsername() : overrideCreds.getUsername();
        try {
            buildInfo.printIfVerbose(Messages.console_session_creating(username, hostname, port));
            Session session = ssh.getSession(username, hostname, port);

            if (StringUtils.isNotEmpty(proxyType) && StringUtils.isNotEmpty(proxyHost)) {
                if (StringUtils.equals(HTTP_PROXY_TYPE, proxyType)) {
                    ProxyHTTP proxyHTTP = new ProxyHTTP(proxyHost, proxyPort);
                    if (StringUtils.isNotEmpty(proxyUser) && StringUtils.isNotEmpty(secretProxyPassword.getPlainText())) {
                        proxyHTTP.setUserPasswd(proxyUser, secretProxyPassword.getPlainText());
                    } else {
                        proxyHTTP.setUserPasswd(null, null);
                    }
                    session.setProxy(proxyHTTP);
                } else if (StringUtils.equals(SOCKS_4_PROXY_TYPE, proxyType)) {
                    ProxySOCKS4 proxySocks4 = new ProxySOCKS4(proxyHost, proxyPort);
                    if (StringUtils.isNotEmpty(proxyUser) && StringUtils.isNotEmpty(secretProxyPassword.getPlainText())) {
                        proxySocks4.setUserPasswd(proxyUser, secretProxyPassword.getPlainText());
                    } else {
                        proxySocks4.setUserPasswd(null, null);
                    }
                    session.setProxy(proxySocks4);
                } else if (StringUtils.equals(SOCKS_5_PROXY_TYPE, proxyType)) {
                    ProxySOCKS5 proxySocks5 = new ProxySOCKS5(proxyHost, proxyPort);
                    if (StringUtils.isNotEmpty(proxyUser) && StringUtils.isNotEmpty(secretProxyPassword.getPlainText())) {
                        proxySocks5.setUserPasswd(proxyUser, secretProxyPassword.getPlainText());
                    } else {
                        proxySocks5.setUserPasswd(null, null);
                    }
                    session.setProxy(proxySocks5);
                }
            }
            return session;
        } catch (JSchException jse) {
            throw new BapPublisherException(Messages.exception_session_create(username, getHostnameTrimmed(), getPort(), jse.getLocalizedMessage()),
                    jse);
        }
    }

    private static BapSshCredentials getPublisherOverrideCredentials(final BPBuildInfo buildInfo) {
        return (BapSshCredentials) buildInfo.get(BPBuildInfo.OVERRIDE_CREDENTIALS_CONTEXT_KEY);
    }

    protected JSch createJSch() {
        return new JSch();
    }

    public BapSshHostConfigurationDescriptor getDescriptor() {
        return Jenkins.get().getDescriptorByType(BapSshHostConfigurationDescriptor.class);
    }

    protected EqualsBuilder addToEquals(final EqualsBuilder builder, final BapSshHostConfiguration that) {
        return super.addToEquals(builder, that)
                .append(keyInfo, that.keyInfo)
                .append(timeout, that.timeout)
                .append(overrideKey, that.overrideKey)
                .append(jumpHost, that.jumpHost)
                .append(disableExec, that.disableExec)
                .append(proxyType, that.proxyType)
                .append(proxyHost, that.proxyHost)
                .append(proxyPort, that.proxyPort)
                .append(proxyUser, that.proxyUser)
                .append(secretProxyPassword, that.secretProxyPassword)
                .append(avoidSameFileUploads, that.avoidSameFileUploads)
                .append(sftpPipelineDepth, that.sftpPipelineDepth);
    }

    @Override
    protected HashCodeBuilder addToHashCode(final HashCodeBuilder builder) {
        return super.addToHashCode(builder)
                .append(keyInfo)
                .append(timeout)
                .append(overrideKey)
                .append(jumpHost)
                .append(disableExec)
                .append(proxyType)
                .append(proxyHost)
                .append(proxyPort)
                .append(proxyUser)
                .append(secretProxyPassword.getPlainText())
                .append(avoidSameFileUploads)
                .append(sftpPipelineDepth);
    }

    @Override
    protected ToStringBuilder addToToString(final ToStringBuilder builder) {
        return super.addToToString(builder)
                .append("keyInfo", keyInfo)
                .append("timeout", timeout)
                .append("overrideKey", overrideKey)
                .append("jumpHost", jumpHost)
                .append("disableExec", disableExec)
                .append("proxyType", proxyType)
                .append("proxyHost", proxyHost)
                .append("proxyPort", proxyPort)
                .append("proxyUser", proxyUser)
                .append("proxyPassword", "xxxxxxx")
                .append("avoidSameFileUploads", avoidSameFileUploads)
                .append("sftpPipelineDepth", sftpPipelineDepth);
    }

    @Override
    public boolean equals(final Object that) {
        if (this == that) return true;
        if (that == null || getClass() != that.getClass()) return false;
        final BapSshHostConfiguration thatHostConfiguration = (BapSshHostConfiguration) that;

        return addToEquals(new EqualsBuilder(), thatHostConfiguration).isEquals();
    }

    @Override
    public int hashCode() {
        return addToHashCode(new HashCodeBuilder()).toHashCode();
    }

    @Override
    public String toString() {
        return addToToString(new ToStringBuilder(this, ToStringStyle.SHORT_PREFIX_STYLE)).toString();
    }

}
