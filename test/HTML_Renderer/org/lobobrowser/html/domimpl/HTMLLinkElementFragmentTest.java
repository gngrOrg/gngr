package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.html.HTMLElement;

class HTMLLinkElementFragmentTest {

  private static final class LinkClickCall {
    final URL url;
    final String target;

    LinkClickCall(final URL url, final String target) {
      this.url = url;
      this.target = target;
    }
  }

  private static final class RecordingRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac = new FakeUserAgentContext();
    final List<LinkClickCall> linkClicks = new ArrayList<>();
    final List<String> fragmentScrolls = new ArrayList<>();

    @Override
    public UserAgentContext getUserAgentContext() {
      return uac;
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
      linkClicks.add(new LinkClickCall(url, target));
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
    }

    @Override
    public void scrollToFragment(final String fragment) {
      fragmentScrolls.add(fragment);
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
    }

    @Override
    public void jobsFinished() {
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static HTMLDocumentImpl parseDoc(final String uri, final String html,
      final RecordingRendererContext rcontext) throws Exception {
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(rcontext.getUserAgentContext(), rcontext);
    return (HTMLDocumentImpl) builder.parse(new InputSourceImpl(new StringReader(html), uri));
  }

  @Test
  void hashFragmentRoutesThroughLinkClickedWithResolvedUrl() throws Exception {
    final RecordingRendererContext rcontext = new RecordingRendererContext();
    final HTMLDocumentImpl doc = parseDoc("https://example.com/page.html",
        "<html><body>"
        + "<a id='a1' href='#sec1'>S1</a>"
        + "<a id='a2' href='#'>Top</a>"
        + "<a id='a3' href='  #sec2  '>S2</a>"
        + "</body></html>",
        rcontext);

    final HTMLLinkElementImpl a1 = (HTMLLinkElementImpl) doc.getElementById("a1");
    assertTrue(a1.navigate());
    assertEquals(1, rcontext.linkClicks.size());
    assertEquals("https://example.com/page.html#sec1", rcontext.linkClicks.get(0).url.toExternalForm());
    assertNull(rcontext.linkClicks.get(0).target);
    assertTrue(rcontext.fragmentScrolls.isEmpty());

    final HTMLLinkElementImpl a2 = (HTMLLinkElementImpl) doc.getElementById("a2");
    assertTrue(a2.navigate());
    assertEquals(2, rcontext.linkClicks.size());
    assertEquals("https://example.com/page.html#", rcontext.linkClicks.get(1).url.toExternalForm());
    assertEquals("", rcontext.linkClicks.get(1).url.getRef());

    final HTMLLinkElementImpl a3 = (HTMLLinkElementImpl) doc.getElementById("a3");
    assertTrue(a3.navigate());
    assertEquals(3, rcontext.linkClicks.size());
    assertEquals("https://example.com/page.html#sec2", rcontext.linkClicks.get(2).url.toExternalForm());
  }

  @Test
  void relativeAndAbsoluteSamePageFragmentLinksAndTargetsRouteThroughLinkClicked() throws Exception {
    final RecordingRendererContext rcontext = new RecordingRendererContext();
    final HTMLDocumentImpl doc = parseDoc("https://example.com/page.html",
        "<html><body>"
        + "<a id='rel' href='page.html#sec3'>Rel</a>"
        + "<a id='abs' href='https://example.com/page.html#sec3'>Abs</a>"
        + "<a id='blank' href='#sec1' target='_blank'>Blank</a>"
        + "</body></html>",
        rcontext);

    assertTrue(((HTMLLinkElementImpl) doc.getElementById("rel")).navigate());
    assertTrue(((HTMLLinkElementImpl) doc.getElementById("abs")).navigate());
    assertTrue(((HTMLLinkElementImpl) doc.getElementById("blank")).navigate());

    assertEquals(3, rcontext.linkClicks.size());
    assertEquals("https://example.com/page.html#sec3", rcontext.linkClicks.get(0).url.toExternalForm());
    assertEquals("https://example.com/page.html#sec3", rcontext.linkClicks.get(1).url.toExternalForm());
    assertEquals("https://example.com/page.html#sec1", rcontext.linkClicks.get(2).url.toExternalForm());
    assertEquals("_blank", rcontext.linkClicks.get(2).target);
  }

  @Test
  void baseHrefIsUsedWhenResolvingFragmentLink() throws Exception {
    final RecordingRendererContext rcontext = new RecordingRendererContext();
    final HTMLDocumentImpl doc = parseDoc("https://example.com/page.html",
        "<html><head><base href='https://other.example/doc.html'></head>"
        + "<body><a id='a1' href='#sec1'>S1</a></body></html>",
        rcontext);

    assertTrue(((HTMLLinkElementImpl) doc.getElementById("a1")).navigate());
    assertEquals(1, rcontext.linkClicks.size());
    assertEquals("https://other.example/doc.html#sec1", rcontext.linkClicks.get(0).url.toExternalForm());
  }

  @Test
  void missingHrefDisabledAndJavascriptLinksDoNotNavigateOrScroll() throws Exception {
    final RecordingRendererContext rcontext = new RecordingRendererContext();
    final HTMLDocumentImpl doc = parseDoc("https://example.com/page.html",
        "<html><body>"
        + "<a id='nohref'>No href</a>"
        + "<a id='disabled' href='#sec1'>Disabled</a>"
        + "<a id='js' href='javascript:void(0)'>JS</a>"
        + "</body></html>",
        rcontext);

    assertFalse(((HTMLLinkElementImpl) doc.getElementById("nohref")).navigate());

    final HTMLLinkElementImpl disabledLink = (HTMLLinkElementImpl) doc.getElementById("disabled");
    disabledLink.setDisabled(true);
    assertFalse(disabledLink.navigate());

    assertFalse(((HTMLLinkElementImpl) doc.getElementById("js")).navigate());
    assertTrue(rcontext.linkClicks.isEmpty());
    assertTrue(rcontext.fragmentScrolls.isEmpty());
  }

  @Test
  void missingBaseUriFallsBackToScrollToFragmentForSelfTargetOnly() throws Exception {
    final RecordingRendererContext rcontext = new RecordingRendererContext();
    final HTMLDocumentImpl doc = parseDoc(null,
        "<html><body>"
        + "<a id='self' href='#sec1'>S1</a>"
        + "<a id='blank' href='#sec1' target='_blank'>Blank</a>"
        + "</body></html>",
        rcontext);

    assertTrue(((HTMLLinkElementImpl) doc.getElementById("self")).navigate());
    assertEquals(List.of("sec1"), rcontext.fragmentScrolls);
    assertTrue(rcontext.linkClicks.isEmpty());

    assertFalse(((HTMLLinkElementImpl) doc.getElementById("blank")).navigate());
    assertEquals(1, rcontext.fragmentScrolls.size());
    assertTrue(rcontext.linkClicks.isEmpty());
  }
}
