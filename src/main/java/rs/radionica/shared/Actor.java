package rs.radionica.shared;

import org.springframework.security.core.context.SecurityContextHolder;

public final class Actor {
    private Actor() {}

    public static String name() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? "system" : a.getName();
    }

    public static boolean owner() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getAuthorities().stream().anyMatch(r -> r.getAuthority().equals("ROLE_OWNER"));
    }

    public static boolean reception() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        return a != null
                && a.getAuthorities().stream().anyMatch(r
                        -> r.getAuthority().equals("ROLE_OWNER")
                                || r.getAuthority().equals("ROLE_RECEPTION"));
    }

    public static boolean mechanic() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(role -> role.getAuthority().equals("ROLE_MECHANIC"));
    }

    public static void receptionOnly() {
        Rules.require(reception(), "Ovu radnju obavlja prijem ili vlasnik.");
    }

    public static void ownerOnly() {
        Rules.require(owner(), "Ovu radnju može izvršiti samo vlasnik.");
    }
}
