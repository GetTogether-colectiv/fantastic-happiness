import { Injectable, signal } from '@angular/core';
import { DayPlanRequest, PlannedStop } from '../../core/models/planner.model';

export interface SavedPlan {
  request: DayPlanRequest;
  stops: PlannedStop[];
}

@Injectable({ providedIn: 'root' })
export class PlannerStateService {
  private readonly saved = signal<SavedPlan | null>(null);

  readonly lastPlan = this.saved.asReadonly();

  save(plan: SavedPlan): void {
    this.saved.set(plan);
  }

  clear(): void {
    this.saved.set(null);
  }
}
