import { Component, inject } from '@angular/core';
import { MAT_BOTTOM_SHEET_DATA, MatBottomSheetRef } from '@angular/material/bottom-sheet';
import { RouterLink } from '@angular/router';
import { User } from '../../../../core/models/user.model';
import { AvatarComponent } from '../../../../shared/components/avatar/avatar.component';

export interface FriendsGoingSheetData {
  friends: User[];
}

@Component({
  selector: 'app-friends-going-sheet',
  imports: [AvatarComponent, RouterLink],
  templateUrl: './friends-going-sheet.component.html',
  styleUrl: './friends-going-sheet.component.scss',
})
export class FriendsGoingSheetComponent {
  protected readonly data = inject<FriendsGoingSheetData>(MAT_BOTTOM_SHEET_DATA);
  private readonly sheetRef = inject(MatBottomSheetRef<FriendsGoingSheetComponent>);

  protected close(): void {
    this.sheetRef.dismiss();
  }
}
