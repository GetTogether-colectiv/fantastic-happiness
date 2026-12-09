import { Provider } from '@angular/core';
import { NEVER } from 'rxjs';
import { CoverageService } from '../../features/coverage/coverage.service';

/** Keeps the Profile "My map" card loading, for specs that open Profile but don't test the map. */
export const STUB_COVERAGE: Provider = { provide: CoverageService, useValue: { loadCoverage: () => NEVER } };
