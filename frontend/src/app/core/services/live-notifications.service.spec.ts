import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { IMessage, RxStomp } from '@stomp/rx-stomp';
import { Subject } from 'rxjs';
import { LiveNotification } from '../models/notification.model';
import { AUTH_STORAGE_KEY, signIn } from '../testing/auth-fixtures';
import { AuthService } from './auth.service';
import { LiveNotificationsService } from './live-notifications.service';

const FRIEND_REQUEST: LiveNotification = {
  type: 'FRIEND_REQUEST',
  payload: { requestId: 40, requesterId: 4, requesterName: 'Carla Rus' },
};

describe('LiveNotificationsService', () => {
  let service: LiveNotificationsService;
  let queue: Subject<IMessage>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(LiveNotificationsService);
    queue = new Subject<IMessage>();
    vi.spyOn(RxStomp.prototype, 'activate').mockImplementation(() => undefined);
    vi.spyOn(RxStomp.prototype, 'watch').mockReturnValue(queue);
  });
  afterEach(() => {
    TestBed.inject(HttpTestingController).verify();
    localStorage.removeItem(AUTH_STORAGE_KEY);
    vi.restoreAllMocks();
  });

  it('connects with the session token and emits notifications pushed to the user queue', () => {
    const configure = vi.spyOn(RxStomp.prototype, 'configure');
    const session = signIn();
    const next = vi.fn();

    service.watch(session).subscribe(next);
    queue.next({ body: JSON.stringify(FRIEND_REQUEST) } as IMessage);

    expect(configure.mock.calls[0][0].connectHeaders).toEqual({
      Authorization: `Bearer ${session.token}`,
    });
    expect(RxStomp.prototype.watch).toHaveBeenCalledWith('/user/queue/notifications');
    expect(next).toHaveBeenCalledWith(FRIEND_REQUEST);
  });

  it('disconnects when no longer watched or when the session ended', async () => {
    const deactivate = vi.spyOn(RxStomp.prototype, 'deactivate').mockResolvedValue();
    const configure = vi.spyOn(RxStomp.prototype, 'configure');
    const session = signIn();

    service.watch(session).subscribe().unsubscribe();
    expect(deactivate).toHaveBeenCalledWith({ force: true });

    deactivate.mockClear();
    service.watch(session).subscribe();
    TestBed.inject(AuthService).clearSession();
    const client = configure.mock.contexts.at(-1) as RxStomp;
    await configure.mock.calls.at(-1)![0].beforeConnect!(client);
    expect(deactivate.mock.contexts).toEqual([client]);
  });
});
