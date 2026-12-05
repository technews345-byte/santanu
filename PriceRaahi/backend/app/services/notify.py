"""Push delivery through Firebase Cloud Messaging when FCM_CREDENTIALS_FILE is configured.
Every notification is also stored, so the app can show alert history even without push."""
import logging

from ..config import get_settings

log = logging.getLogger("priceraahi.notify")
_app = None


def _firebase():
    global _app
    path = get_settings().fcm_credentials_file
    if not path:
        return None
    if _app is None:
        import firebase_admin
        from firebase_admin import credentials
        _app = firebase_admin.initialize_app(credentials.Certificate(path))
    return _app


def send_push(token: str | None, title: str, body: str, data: dict[str, str]) -> bool:
    if not token:
        return False
    try:
        app = _firebase()
        if app is None:
            return False
        from firebase_admin import messaging
        # Data message: the app shows it itself, so quiet hours on the phone are respected.
        messaging.send(messaging.Message(token=token, data={"title": title, "body": body, **data}), app=app)
        return True
    except Exception as e:  # push failure must not lose the stored notification
        log.warning("FCM send failed: %s", e)
        return False
