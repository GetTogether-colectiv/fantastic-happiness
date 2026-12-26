import { DatePipe } from '@angular/common';
import {
  Component,
  TemplateRef,
  computed,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { EventPost } from '../../../../../core/models/post.model';
import { AuthService } from '../../../../../core/services/auth.service';
import { AvatarComponent } from '../../../../../shared/components/avatar/avatar.component';
import { StarRatingComponent } from '../../../../../shared/components/star-rating/star-rating.component';
import { PhotoViewerComponent, PhotoViewerData } from '../photo-viewer/photo-viewer.component';
import { PostCommentsComponent } from '../post-comments/post-comments.component';

@Component({
  selector: 'app-post-card',
  imports: [AvatarComponent, DatePipe, MatDialogModule, PostCommentsComponent, StarRatingComponent],
  templateUrl: './post-card.component.html',
  styleUrl: './post-card.component.scss',
})
export class PostCardComponent {
  readonly post = input.required<EventPost>();
  /** True while the change asked for on this post is being saved, so it cannot be asked twice. */
  readonly busy = input(false);
  readonly editRequested = output<EventPost>();
  readonly deleteConfirmed = output<EventPost>();
  private readonly dialog = inject(MatDialog);
  private readonly auth = inject(AuthService);

  protected readonly isOwnPost = computed(() => this.auth.currentUser()?.id === this.post().userId);
  private readonly deleteConfirmation = viewChild.required<TemplateRef<unknown>>('deleteConfirmation');
  protected readonly commentsOpen = signal(false);
  protected readonly commentCount = linkedSignal(() => this.post().commentCount);

  protected askToDelete(): void {
    this.dialog
      .open<unknown, unknown, boolean>(this.deleteConfirmation(), {
        width: '400px',
        maxWidth: 'calc(100vw - 32px)',
        ariaLabelledBy: 'delete-post-title',
        ariaDescribedBy: 'delete-post-message',
        autoFocus: '.keep-post',
      })
      .afterClosed()
      .subscribe((confirmed) => {
        if (confirmed === true) {
          this.deleteConfirmed.emit(this.post());
        }
      });
  }

  protected openPhoto(index: number): void {
    this.dialog.open<PhotoViewerComponent, PhotoViewerData>(PhotoViewerComponent, {
      data: { photoUrls: this.post().photoUrls, startIndex: index },
      ariaLabel: `Photos by ${this.post().authorName}`,
      width: '100vw',
      height: '100dvh',
      maxWidth: '100vw',
      maxHeight: '100dvh',
      panelClass: 'photo-viewer-panel',
    });
  }
}
