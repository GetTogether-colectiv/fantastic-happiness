import { TestBed } from '@angular/core/testing';
import { LocationService } from './location.service';

describe('LocationService', () => {
  let service: LocationService;
  let getCurrentPosition: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    getCurrentPosition = vi.fn();
    vi.stubGlobal('navigator', { geolocation: { getCurrentPosition } });
    service = TestBed.inject(LocationService);
  });

  afterEach(() => vi.unstubAllGlobals());

  it('asks the browser once and remembers the position', async () => {
    getCurrentPosition.mockImplementation((success: PositionCallback) =>
      success({ coords: { latitude: 46.77, longitude: 23.6 } } as GeolocationPosition),
    );

    expect(await service.locate()).toEqual({ latitude: 46.77, longitude: 23.6 });
    expect(await service.locate()).toEqual({ latitude: 46.77, longitude: 23.6 });
    expect(getCurrentPosition).toHaveBeenCalledOnce();
    expect(service.state()).toBe('ready');
  });

  it('shares one browser request between simultaneous callers', async () => {
    getCurrentPosition.mockImplementation((success: PositionCallback) =>
      success({ coords: { latitude: 1, longitude: 2 } } as GeolocationPosition),
    );

    await Promise.all([service.locate(), service.locate()]);

    expect(getCurrentPosition).toHaveBeenCalledOnce();
  });

  it('gives null and stops asking after the user refuses', async () => {
    getCurrentPosition.mockImplementation((_: PositionCallback, failure: PositionErrorCallback) =>
      failure({} as GeolocationPositionError),
    );

    expect(await service.locate()).toBeNull();
    expect(await service.locate()).toBeNull();
    expect(getCurrentPosition).toHaveBeenCalledOnce();
    expect(service.state()).toBe('denied');
  });

  it('is denied when the browser has no geolocation', async () => {
    vi.stubGlobal('navigator', {});

    expect(await service.locate()).toBeNull();
    expect(service.state()).toBe('denied');
  });
});
