package ru.fa.schedule.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.UserRepository;
import java.io.IOException;
import java.util.Set;

public class MembershipGateFilter extends OncePerRequestFilter {
    private final UserRepository users;
    public MembershipGateFilter(UserRepository users) { this.users = users; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String path = request.getServletPath();
        // MockMvc and forwarded requests may expose only the request URI.
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        var auth = SecurityContextHolder.getContext().getAuthentication();
        boolean accountPage = Set.of("/login", "/logout", "/register", "/approval", "/error", "/error/forbidden").contains(path);
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
            && !accountPage && !path.startsWith("/css/") && !path.startsWith("/js/")) {
            AppUser user = users.findByUsername(auth.getName()).orElse(null);
            if (user != null && user.approvalStatus != ApprovalStatus.APPROVED) {
                response.sendRedirect(request.getContextPath() + "/approval"); return;
            }
            if (user != null && user.role == Role.SUPER_ADMIN && !path.startsWith("/system/")) {
                response.sendRedirect(request.getContextPath() + "/system/schools"); return;
            }
        }
        chain.doFilter(request, response);
    }
}
