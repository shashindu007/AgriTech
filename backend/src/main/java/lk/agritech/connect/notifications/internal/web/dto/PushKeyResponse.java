package lk.agritech.connect.notifications.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Our public key for push messages (ATC-088).
 *
 * @param publicKey the {@code applicationServerKey} for {@code PushManager.subscribe};
 * null when this server has no push
 */
public record PushKeyResponse(@Schema(nullable = true) String publicKey) {

}
