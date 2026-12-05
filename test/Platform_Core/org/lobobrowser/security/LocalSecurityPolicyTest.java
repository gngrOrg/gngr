package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FilePermission;
import java.net.URL;
import java.security.CodeSource;
import java.security.PermissionCollection;
import java.security.cert.Certificate;
import java.util.PropertyPermission;

import org.junit.jupiter.api.Test;

class LocalSecurityPolicyTest {

  @Test
  void jsJarGetsMinimalRhinoConfigPermissionsWithoutWildcardAccess() throws Exception {
    final URL jsJarUrl = new File("js.jar").getAbsoluteFile().toURI().toURL();
    final CodeSource cs = new CodeSource(jsJarUrl, (Certificate[]) null);

    final PermissionCollection permissions = LocalSecurityPolicy.getInstance().getPermissions(cs);

    assertTrue(permissions.implies(new PropertyPermission("rhino.debugConfig", "read")));
    assertTrue(permissions.implies(new PropertyPermission("java.vm.name", "read")));
    assertTrue(permissions.implies(new PropertyPermission("line.separator", "read")));
    assertTrue(permissions.implies(new PropertyPermission("rhino.stack.style", "read")));
    assertTrue(permissions.implies(new RuntimePermission("getClassLoader")));

    assertFalse(permissions.implies(new PropertyPermission("*", "read,write")));
    assertFalse(permissions.implies(new RuntimePermission("getenv.*")));
    assertFalse(permissions.implies(new FilePermission("rhino.config", "read")));
    assertFalse(permissions.implies(new FilePermission("rhino-test.config", "read")));
  }
}
