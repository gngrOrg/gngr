/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2015 Uproot Labs India Pvt Ltd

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

package org.lobobrowser.ua;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

public final class ImageResponse {
  public static enum State {loading, loaded, error}

  public final State state;
  public final @Nullable Image img;

  public ImageResponse() {
    this.state = State.loading;
    this.img = null;
  }

  public ImageResponse(final State state, final @Nullable Image img) {
    this.state = state;
    this.img = img;
  }

  private static boolean isImageBitsReady(final @NonNull Image img) {
    if (img.getWidth(null) < 0 || img.getHeight(null) < 0) {
      return false;
    }
    if (img instanceof BufferedImage) {
      return true;
    }
    final int flags = Toolkit.getDefaultToolkit().checkImage(img, -1, -1, null);
    return (flags & (ImageObserver.ALLBITS | ImageObserver.FRAMEBITS)) != 0;
  }

  public boolean isDecoded() {
    if (state == State.loaded) {
      assert(img != null);
      @NonNull final Image imgLocal = img;
      return isImageBitsReady(imgLocal);
    } else {
      return false;
    }
  }

  public boolean isReadyToPaint() {
    if (state == State.loaded) {
      assert(img != null);
      @NonNull final Image imgLocal = img;
      return isImageBitsReady(imgLocal);
    } else {
      return state != State.loading;
    }
  }

  @Override
  public String toString() {
    return "ImageResponse: " + state + ", " + img;
  }
}
