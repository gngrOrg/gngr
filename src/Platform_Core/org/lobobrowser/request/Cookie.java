/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    verion 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on Jun 2, 2005
 */
package org.lobobrowser.request;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * @author J. H. S.
 */
public class Cookie {
  private final String name;
  private final String value;

  /**
   * @param name
   * @param value
   */
  public Cookie(final String name, final String value) {
    super();
    this.name = name;
    this.value = value;
  }

  /**
   * @return Returns the name.
   */
  public String getName() {
    return name;
  }

  /**
   * @return Returns the value.
   */
  public String getValue() {
    return value;
  }

  public String getEncodedName() {
    return URLEncoder.encode(this.name, StandardCharsets.UTF_8);
  }

  public String getEncodedValue() {
    return URLEncoder.encode(this.value, StandardCharsets.UTF_8);
  }

  @Override
  public String toString() {
    return "Cookie[name=" + this.name + ",value=" + this.value + "]";
  }
}
