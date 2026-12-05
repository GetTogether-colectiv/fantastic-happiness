import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { CATEGORY_LABELS } from '../../../core/models/event.model';
import { MyStats, UnlockedStats, Weekday } from '../../../core/models/stats.model';
import { StatsService } from '../../../core/services/stats.service';
import { CategoryBarsComponent } from './category-bars/category-bars.component';
import { StatTileComponent } from './stat-tile/stat-tile.component';

type StatsState = { state: 'loading' } | { state: 'error' } | { state: 'loaded'; stats: MyStats };

interface StatTile {
  emoji: string;
  value: string;
  label: string;
  comment?: string;
}

// Below and above these right-swipe percentages the tile gets a comment.
const PICKY_BELOW_PERCENT = 30;
const UP_FOR_ANYTHING_ABOVE_PERCENT = 70;

@Component({
  selector: 'app-stats-card',
  imports: [RouterLink, CategoryBarsComponent, StatTileComponent],
  templateUrl: './stats-card.component.html',
  styleUrl: './stats-card.component.scss',
})
export class StatsCardComponent {
  private readonly statsService = inject(StatsService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly current = signal<StatsState>({ state: 'loading' });
  protected readonly tiles = computed(() => {
    const current = this.current();
    return current.state === 'loaded' && current.stats.unlocked ? tilesFor(current.stats) : [];
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.current.set({ state: 'loading' });
    this.statsService
      .getMyStats()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (stats) => this.current.set({ state: 'loaded', stats }),
        error: () => this.current.set({ state: 'error' }),
      });
  }
}

/** One tile per stat that has data; null stats are skipped, not shown as 0. */
function tilesFor(stats: UnlockedStats): StatTile[] {
  const tiles: StatTile[] = [
    { emoji: '🎟️', value: `${stats.eventsAttended}`, label: 'events attended' },
    { emoji: '⏱️', value: `${stats.hoursSpent} h`, label: 'spent at events' },
  ];
  if (stats.favoriteCategory) {
    tiles.push({
      emoji: '❤️',
      value: CATEGORY_LABELS[stats.favoriteCategory.category],
      label: `favorite category (${plural(stats.favoriteCategory.events, 'event')})`,
    });
  }
  if (stats.favoriteWeekday) {
    tiles.push({
      emoji: '📅',
      value: weekdayName(stats.favoriteWeekday),
      label: 'your favorite day out',
    });
  }
  if (stats.topLocation) {
    tiles.push({
      emoji: '📍',
      value: stats.topLocation.name,
      label: `your most visited place (${plural(stats.topLocation.visits, 'time')})`,
    });
  }
  if (stats.averageRating !== null) {
    tiles.push({
      emoji: '⭐',
      value: stats.averageRating.toFixed(1),
      label: 'average rating you give',
    });
  }
  if (stats.buddy) {
    tiles.push({
      emoji: '🤝',
      value: stats.buddy.name,
      label: `your event buddy (${plural(stats.buddy.sharedEvents, 'event')} together)`,
    });
  }
  if (stats.rightSwipePercent !== null) {
    tiles.push({
      emoji: '👉',
      value: `${stats.rightSwipePercent}%`,
      label: 'right swipes',
      comment: swipeComment(stats.rightSwipePercent),
    });
  }
  return tiles;
}

function swipeComment(percent: number): string | undefined {
  if (percent < PICKY_BELOW_PERCENT) return "You're picky!";
  if (percent > UP_FOR_ANYTHING_ABOVE_PERCENT) return "You're up for anything!";
  return undefined;
}

function weekdayName(weekday: Weekday): string {
  return weekday.charAt(0) + weekday.slice(1).toLowerCase();
}

function plural(count: number, word: string): string {
  return `${count} ${word}${count === 1 ? '' : 's'}`;
}
