package org.lobobrowser.html.domimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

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
import org.lobobrowser.html.ScrollLogicalPosition;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLElement;

class ElementScrollIntoViewTest {

  private static final class ScrollCall {
    final Node node;
    final ScrollLogicalPosition block;
    final ScrollLogicalPosition inline;

    ScrollCall(final Node node, final ScrollLogicalPosition block, final ScrollLogicalPosition inline) {
      this.node = node;
      this.block = block;
      this.inline = inline;
    }
  }

  private static final class RecordingRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;
    final List<ScrollCall> calls = new ArrayList<>();

    RecordingRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return uac;
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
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

    @Override
    public void scrollIntoView(final Node node, final ScrollLogicalPosition block, final ScrollLogicalPosition inline) {
      calls.add(new ScrollCall(node, block, inline));
    }
  }

  private static void evalJs(final HTMLDocumentImpl doc, final String script) {
    final Context ctx = doc.getWindow().getContextFactory().enterContext();
    try {
      final Scriptable scope = doc.getWindow().getWindowScope();
      ctx.evaluateString(scope, script, "test.js", 1, null);
    } finally {
      Context.exit();
    }
  }

  @Test
  void scrollIntoViewFromJsSupportsTrAndElementOverloadsAndOptions() throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext();
    final RecordingRendererContext rcontext = new RecordingRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final String html = "<html><body>"
        + "<table><tbody>"
        + "<tr id='row1'><td>One</td></tr>"
        + "<tr id='row2'><td>Two</td></tr>"
        + "</tbody></table>"
        + "<div id='box'>Box</div>"
        + "</body></html>";
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "https://example.com/index.html"));
    final Element row2 = doc.getElementById("row2");
    final Element box = doc.getElementById("box");

    evalJs(doc,
        "var r = document.getElementById('row2');"
        + "r.scrollIntoView();"
        + "r.scrollIntoView(true);"
        + "r.scrollIntoView(false);"
        + "r.scrollIntoView(undefined);"
        + "r.scrollIntoView(null);"
        + "r.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'end' });"
        + "r.scrollIntoView({ block: 'nearest' });"
        + "r.scrollIntoView(0);"
        + "r.scrollIntoView(1);"
        + "r.scrollIntoView(true, 'ignored');"
        + "document.getElementById('box').scrollIntoView();"
        + "document.createElement('tr').scrollIntoView();");

    assertEquals(11, rcontext.calls.size());

    assertCall(rcontext.calls.get(0), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(1), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(2), row2, ScrollLogicalPosition.END, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(3), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(4), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(5), row2, ScrollLogicalPosition.CENTER, ScrollLogicalPosition.END);
    assertCall(rcontext.calls.get(6), row2, ScrollLogicalPosition.NEAREST, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(7), row2, ScrollLogicalPosition.END, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(8), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(9), row2, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
    assertCall(rcontext.calls.get(10), box, ScrollLogicalPosition.START, ScrollLogicalPosition.NEAREST);
  }

  private static void assertCall(final ScrollCall call, final Node expectedNode,
      final ScrollLogicalPosition expectedBlock, final ScrollLogicalPosition expectedInline) {
    assertSame(expectedNode, call.node);
    assertEquals(expectedBlock, call.block);
    assertEquals(expectedInline, call.inline);
  }
}
