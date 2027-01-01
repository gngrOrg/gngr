package org.lobobrowser.request;

import java.security.Policy;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.settings.AppearanceSettings;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.SecurityUtil;

public class UserAgentContextImpl implements UserAgentContext {
  private static final Logger logger = Logger.getLogger(UserAgentContextImpl.class.getName());
  // Media names supported here
  private static final Set<String> mediaNames = Set.of("screen", "tv", "tty", "all");
  private final NavigatorFrame frame;
  private final CookieStore cookieStoreOverride;

  public UserAgentContextImpl(final NavigatorFrame frame) {
    this(frame, null);
  }

  UserAgentContextImpl(final NavigatorFrame frame, final CookieStore cookieStoreOverride) {
    this.frame = frame;
    this.cookieStoreOverride = cookieStoreOverride;
  }

  private static boolean isHttpOrHttps(final java.net.URL url) {
    if (url == null) {
      return false;
    }
    final String protocol = url.getProtocol();
    return "http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol);
  }

  public boolean isMedia(final String mediaName) {
    return mediaNames.contains(mediaName.toLowerCase());
  }

  public void warn(final String message, final Throwable throwable) {
    logger.log(Level.WARNING, message, throwable);
  }

  public void error(final String message, final Throwable throwable) {
    logger.log(Level.SEVERE, message, throwable);
  }

  public void warn(final String message) {
    logger.warning(message);
  }

  public void error(final String message) {
    logger.log(Level.SEVERE, message);
  }

  public NetworkRequest createHttpRequest() {
    return this.frame.createNetworkRequest();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppCodeName()
   */
  public String getAppCodeName() {
    return UserAgentImpl.getInstance().getName();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppMinorVersion()
   */
  public String getAppMinorVersion() {
    return UserAgentImpl.getInstance().getMinorVersion();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppName()
   */
  public String getAppName() {
    return UserAgentImpl.getInstance().getName();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppVersion()
   */
  public String getAppVersion() {
    return UserAgentImpl.getInstance().getMajorVersion();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getBrowserLanguage()
   */
  public String getBrowserLanguage() {
    return "EN"; // TODO
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getPlatform()
   */
  public String getPlatform() {
    return System.getProperty("os.name");
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getUserAgent()
   */
  public String getUserAgent() {
    final String ua = UserAgentImpl.getInstance().getUserAgentString();
    return ua != null ? ua : "";
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#isCookieEnabled()
   */
  public boolean isCookieEnabled() {
    // TODO: Settings
    return true;
  }

  public String getCookie(final java.net.URL url) {
    if (!isHttpOrHttps(url) || !isRequestPermitted(new Request(url, RequestKind.Cookie))) {
      return "";
    }
    // Requires privileges.
    return cookieStoreOverride != null
        ? RequestEngine.getCookie(cookieStoreOverride, url)
        : RequestEngine.getInstance().getCookie(url);
  }

  public boolean isScriptingEnabled() {
    // TODO: Settings
    return true;
  }

  public void setCookie(final java.net.URL url, final String cookieSpec) {
    if (!isHttpOrHttps(url) || !isRequestPermitted(new Request(url, RequestKind.Cookie))) {
      return;
    }
    // Requires privileges.
    if (cookieStoreOverride != null) {
      RequestEngine.setCookie(cookieStoreOverride, url, cookieSpec);
    } else {
      RequestEngine.getInstance().setCookie(url, cookieSpec);
    }
  }

  public Policy getSecurityPolicy() {
    return org.lobobrowser.security.LocalSecurityPolicy.getInstance();
  }

  public int getScriptingOptimizationLevel() {
    // TODO: Settings
    return -1;
  }

  public String getVendor() {
    return "The Lobo Project";
  }

  public String getProduct() {
    return this.getAppName();
  }

  public boolean isExternalCSSEnabled() {
    return true;
  }

  public boolean isInternalCSSEnabled() {
    return true;
  }

  public boolean isRequestPermitted(final Request request) {
    return false;
  }

  @Override
  public float getFontScale() {
    return SecurityUtil.doPrivileged(() -> AppearanceSettings.getInstance().getContentFontScale());
  }

  @Override
  public int getMinimumFontSize() {
    return SecurityUtil.doPrivileged(() -> AppearanceSettings.getInstance().getMinContentFontSize());
  }
}
