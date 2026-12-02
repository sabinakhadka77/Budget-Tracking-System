package np.edu.semester.budget.util;

import np.edu.semester.budget.model.User;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Holds the signed-in user and the time of their last activity. One instance is created by
 * AppContext and handed to the UI, so there is no global mutable "current user".
 */
public final class SessionContext {

    private final Clock clock;
    private volatile User user;
    private volatile Instant lastActivity;

    public SessionContext(Clock clock) {
        this.clock = clock;
        this.lastActivity = clock.instant();
    }

    public void login(User signedIn) {
        this.user = signedIn.withoutSecret();
        touch();
    }

    public void logout() {
        this.user = null;
    }

    public boolean isLoggedIn() {
        return user != null;
    }

    public User user() {
        User u = user;
        if (u == null) {
            throw new IllegalStateException("No user is signed in.");
        }
        return u;
    }

    public int userId() {
        return user().id();
    }

    /** Replaces the cached profile after the user edits it. */
    public void refreshUser(User updated) {
        this.user = updated.withoutSecret();
    }

    public void touch() {
        this.lastActivity = clock.instant();
    }

    public Duration idleTime() {
        return Duration.between(lastActivity, clock.instant());
    }
}
