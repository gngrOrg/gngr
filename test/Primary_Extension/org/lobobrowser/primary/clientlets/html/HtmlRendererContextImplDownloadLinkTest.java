/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.primary.clientlets.html;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.gui.FramePanel;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.ParameterInfo;
import org.lobobrowser.ua.RequestType;
import org.lobobrowser.ua.TargetType;
import org.w3c.dom.html.HTMLElement;

class HtmlRendererContextImplDownloadLinkTest {

  private static final class RecordingFramePanel extends FramePanel {
    private static final long serialVersionUID = 1L;

    URL navigatedUrl;
    String navigatedMethod;
    ParameterInfo navigatedParamInfo;
    TargetType navigatedTarget;
    RequestType navigatedRequestType;

    URL clickedUrl;
    TargetType clickedTarget;
    Object clickedLinkObject;

    @Override
    public void navigate(final @NonNull URL url, final String method, final ParameterInfo paramInfo,
        final TargetType type, final RequestType requestType) {
      this.navigatedUrl = url;
      this.navigatedMethod = method;
      this.navigatedParamInfo = paramInfo;
      this.navigatedTarget = type;
      this.navigatedRequestType = requestType;
    }

    @Override
    public void linkClicked(final @NonNull URL url, final TargetType targetType, final Object linkObject) {
      this.clickedUrl = url;
      this.clickedTarget = targetType;
      this.clickedLinkObject = linkObject;
    }
  }

  private static HTMLDocumentImpl newDocument() {
    return new HTMLDocumentImpl(new FakeUserAgentContext(), null, null, null, "https://example.test/");
  }

  @Test
  void anchorWithDownloadAttributeNavigatesWithDownloadRequestType() throws Exception {
    final HTMLDocumentImpl doc = newDocument();
    final HTMLElement anchor = (HTMLElement) doc.createElement("a");
    anchor.setAttribute("href", "https://example.test/notes.txt");
    anchor.setAttribute("download", "");

    final RecordingFramePanel frame = new RecordingFramePanel();
    final HtmlRendererContextImpl ctx = HtmlRendererContextImpl.getHtmlRendererContext(frame);
    final @NonNull URL url = new URL("https://example.test/notes.txt");

    ctx.linkClicked(anchor, url, null);

    assertTrue(HtmlRendererContextImpl.isDownloadLink(anchor));
    assertEquals(url, frame.navigatedUrl);
    assertEquals("GET", frame.navigatedMethod);
    assertNull(frame.navigatedParamInfo);
    assertEquals(TargetType.SELF, frame.navigatedTarget);
    assertEquals(RequestType.DOWNLOAD, frame.navigatedRequestType);
    assertNull(frame.clickedUrl);
  }

  @Test
  void anchorWithDownloadAndTargetBlankIgnoresTarget() throws Exception {
    final HTMLDocumentImpl doc = newDocument();
    final HTMLElement anchor = (HTMLElement) doc.createElement("a");
    anchor.setAttribute("href", "https://example.test/notes.txt");
    anchor.setAttribute("download", "custom.txt");
    anchor.setAttribute("target", "_blank");

    final RecordingFramePanel frame = new RecordingFramePanel();
    final HtmlRendererContextImpl ctx = HtmlRendererContextImpl.getHtmlRendererContext(frame);
    final @NonNull URL url = new URL("https://example.test/notes.txt");

    ctx.linkClicked(anchor, url, "_blank");

    assertEquals(url, frame.navigatedUrl);
    assertEquals(TargetType.SELF, frame.navigatedTarget);
    assertEquals(RequestType.DOWNLOAD, frame.navigatedRequestType);
    assertNull(frame.clickedUrl);
  }

  @Test
  void anchorWithoutDownloadAttributeUsesClickNavigation() throws Exception {
    final HTMLDocumentImpl doc = newDocument();
    final HTMLElement anchor = (HTMLElement) doc.createElement("a");
    anchor.setAttribute("href", "https://example.test/notes.txt");

    final RecordingFramePanel frame = new RecordingFramePanel();
    final HtmlRendererContextImpl ctx = HtmlRendererContextImpl.getHtmlRendererContext(frame);
    final @NonNull URL url = new URL("https://example.test/notes.txt");

    ctx.linkClicked(anchor, url, null);

    assertFalse(HtmlRendererContextImpl.isDownloadLink(anchor));
    assertEquals(url, frame.clickedUrl);
    assertEquals(TargetType.SELF, frame.clickedTarget);
    assertSame(anchor, frame.clickedLinkObject);
    assertNull(frame.navigatedUrl);
  }

  @Test
  void linkElementWithDownloadAttributeDoesNotTriggerDownload() throws Exception {
    final HTMLDocumentImpl doc = newDocument();
    final HTMLElement link = (HTMLElement) doc.createElement("link");
    link.setAttribute("href", "https://example.test/style.css");
    link.setAttribute("download", "");

    final RecordingFramePanel frame = new RecordingFramePanel();
    final HtmlRendererContextImpl ctx = HtmlRendererContextImpl.getHtmlRendererContext(frame);
    final @NonNull URL url = new URL("https://example.test/style.css");

    ctx.linkClicked(link, url, null);

    assertFalse(HtmlRendererContextImpl.isDownloadLink(link));
    assertEquals(url, frame.clickedUrl);
    assertEquals(TargetType.SELF, frame.clickedTarget);
    assertSame(link, frame.clickedLinkObject);
    assertNull(frame.navigatedUrl);
  }

  @Test
  void areaWithDownloadAttributeNavigatesWithDownloadRequestType() throws Exception {
    final HTMLDocumentImpl doc = newDocument();
    final HTMLElement area = (HTMLElement) doc.createElement("area");
    area.setAttribute("href", "https://example.test/map.png");
    area.setAttribute("download", "");

    final RecordingFramePanel frame = new RecordingFramePanel();
    final HtmlRendererContextImpl ctx = HtmlRendererContextImpl.getHtmlRendererContext(frame);
    final @NonNull URL url = new URL("https://example.test/map.png");

    ctx.linkClicked(area, url, null);

    assertTrue(HtmlRendererContextImpl.isDownloadLink(area));
    assertEquals(url, frame.navigatedUrl);
    assertEquals(TargetType.SELF, frame.navigatedTarget);
    assertEquals(RequestType.DOWNLOAD, frame.navigatedRequestType);
    assertNull(frame.clickedUrl);
  }
}
