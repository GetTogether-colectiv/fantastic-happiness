import { Component, effect, input, model, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import {
  ALLOWED_PHOTO_TYPES,
  INVALID_PHOTO_MESSAGE,
  isValidPhoto,
} from '../../../core/models/photo.model';

/** Picks the cover photo of an event. Nothing is uploaded here; the form does it when it is saved. */
@Component({
  selector: 'app-cover-picker',
  imports: [MatIconModule],
  templateUrl: './cover-picker.component.html',
  styleUrl: './cover-picker.component.scss',
})
export class CoverPickerComponent {
  /** The cover the event already has; becomes null when the user removes it. */
  readonly savedUrl = model<string | null>(null);
  /** The new photo, not uploaded yet. */
  readonly file = model<File | null>(null);
  readonly disabled = input(false);

  protected readonly acceptedTypes = ALLOWED_PHOTO_TYPES.join(',');
  protected readonly previewUrl = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly dragging = signal(false);

  constructor() {
    effect((onCleanup) => {
      const file = this.file();
      if (!file) {
        this.previewUrl.set(this.savedUrl());
        return;
      }
      const objectUrl = URL.createObjectURL(file);
      this.previewUrl.set(objectUrl);
      onCleanup(() => URL.revokeObjectURL(objectUrl));
    });
  }

  protected pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    // Clearing the input lets the user pick the same file again after removing it.
    input.value = '';
    this.select(file);
  }

  protected dragOver(event: DragEvent): void {
    // Without this the browser would open the dropped file instead of giving it to the page.
    event.preventDefault();
    this.dragging.set(!this.disabled());
  }

  protected drop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    if (!this.disabled()) {
      this.select(event.dataTransfer?.files[0]);
    }
  }

  protected remove(): void {
    this.file.set(null);
    this.savedUrl.set(null);
    this.error.set(null);
  }

  private select(file: File | undefined): void {
    if (!file) {
      return;
    }
    if (!isValidPhoto(file)) {
      this.error.set(INVALID_PHOTO_MESSAGE);
      return;
    }
    this.error.set(null);
    this.file.set(file);
  }
}
