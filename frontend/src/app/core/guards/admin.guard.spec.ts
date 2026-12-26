import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, provideRouter } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { adminGuard } from './admin.guard';

describe('adminGuard', () => {
  const run = (isAdmin: boolean) => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isAdmin: signal(isAdmin) } },
      ],
    });
    return TestBed.runInInjectionContext(() =>
      adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
  };

  it('lets an admin in', () => {
    expect(run(true)).toBe(true);
  });

  it('sends everyone else to Discover', () => {
    expect(String(run(false))).toBe(
      String(TestBed.inject(Router).createUrlTree(['/discover'])),
    );
  });
});
