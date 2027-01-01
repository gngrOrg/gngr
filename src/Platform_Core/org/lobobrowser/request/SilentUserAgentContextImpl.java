package org.lobobrowser.request;

import java.security.Policy;
import java.util.Set;

import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.security.AddressSpace;
import org.lobobrowser.settings.AppearanceSettings;
import org.lobobrowser.ua.NavigatorFrame;
import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.UserAgentContext;
import org.lobobrowser.util.SecurityUtil;

public class SilentUserAgentContextImpl implements UserAgentContext {
  // Media names supported here
  private static final Set<String> mediaNames = Set.of("screen", "tv", "tty", "all");
  private final NavigatorFrame frame;
  private final CookieStore cookieStoreOverride;

  public SilentUserAgentContextImpl(final NavigatorFrame frame) {
    this(frame, null);
  }

  SilentUserAgentContextImpl(final NavigatorFrame frame, final CookieStore cookieStoreOverride) {
    this.frame = frame;
    this.cookieStoreOverride = cookieStoreOverride;
    if (frame == null) {
      throw new IllegalArgumentException("frame should not be null");
    }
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

  public NetworkRequest createHttpRequest() {
    return this.frame.createNetworkRequest();
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppCodeName()
   */
  public String getAppCodeName() {
    return "";
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppMinorVersion()
   */
  public String getAppMinorVersion() {
    return "";
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppName()
   */
  public String getAppName() {
    return "";
  }

  /*
   * (non-Javadoc)
   *
   * @see org.xamjwg.html.HtmlParserContext#getAppVersion()
   */
  public String getAppVersion() {
    return "";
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
    return "";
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
    return "";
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
    return frame.isRequestPermitted(request);
  }

  @Override
  public float getFontScale() {
    return SecurityUtil.doPrivileged(() -> AppearanceSettings.getInstance().getContentFontScale());
  }

  @Override
  public int getMinimumFontSize() {
    return SecurityUtil.doPrivileged(() -> AppearanceSettings.getInstance().getMinContentFontSize());
  }

  NavigatorFrame getFrame() {
    return this.frame;
  }

  NetworkContext getNetworkContext() {
    if (this.frame instanceof FramePanel) {
      return ((FramePanel) this.frame).getNetworkContext();
    }
    return null;
  }

  AddressSpace getFrameAddressSpace() {
    if (this.frame instanceof FramePanel) {
      return ((FramePanel) this.frame).getFrameAddressSpace();
    }
    return null;
  }
}
