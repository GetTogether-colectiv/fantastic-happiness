import { Injectable, inject } from '@angular/core';
import { RxStomp } from '@stomp/rx-stomp';
import { Observable, map } from 'rxjs';
import { AUTHORIZATION_HEADER, bearerToken, websocketUrl } from '../api.config';
import { AuthResponse } from '../models/auth.model';
import { LiveNotification } from '../models/notification.model';
import { AuthService } from './auth.service';

const NOTIFICATION_QUEUE = '/user/queue/notifications';
const RECONNECT_DELAY_MS = 3000;

@Injectable({ providedIn: 'root' })
export class LiveNotificationsService {
  private readonly auth = inject(AuthService);

  watch(session: AuthResponse): Observable<LiveNotification> {
    return new Observable<LiveNotification>((subscriber) => {
      const client = new RxStomp();
      const stop = () => void client.deactivate({ force: true }).catch(() => undefined);
      client.configure({
        brokerURL: websocketUrl(),
        connectHeaders: { [AUTHORIZATION_HEADER]: bearerToken(session.token) },
        beforeConnect: () => {
          if (this.auth.session() !== session || !this.auth.isLoggedIn()) stop();
        },
        reconnectDelay: RECONNECT_DELAY_MS,
      });
      const notifications = client
        .watch(NOTIFICATION_QUEUE)
        .pipe(map((message) => JSON.parse(message.body) as LiveNotification))
        .subscribe(subscriber);
      const rejections = client.stompErrors$.subscribe(stop);
      client.activate();
      return () => {
        notifications.unsubscribe();
        rejections.unsubscribe();
        stop();
      };
    });
  }
}
