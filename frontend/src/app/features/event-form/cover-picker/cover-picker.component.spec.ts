import { ComponentFixture, TestBed } from '@angular/core/testing';
import { INVALID_PHOTO_MESSAGE, MAX_PHOTO_SIZE_BYTES } from '../../../core/models/photo.model';
import { CoverPickerComponent } from './cover-picker.component';

const SAVED_URL = '/api/photos/saved.jpg';
const OBJECT_URL = 'blob:preview';

describe('CoverPickerComponent', () => {
  let fixture: ComponentFixture<CoverPickerComponent>;
  let root: HTMLElement;

  beforeEach(() => {
    // jsdom does not implement object URLs.
    URL.createObjectURL = vi.fn(() => OBJECT_URL);
    URL.revokeObjectURL = vi.fn();
    fixture = TestBed.createComponent(CoverPickerComponent);
    root = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  });

  function photo(type = 'image/jpeg', size = 3): File {
    return new File([new Uint8Array(size)], 'cover', { type });
  }

  function pick(file: File): void {
    const input = root.querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function drop(file: File): void {
    const event = new Event('drop', { cancelable: true });
    Object.defineProperty(event, 'dataTransfer', { value: { files: [file] } });
    root.querySelector('.drop-zone')!.dispatchEvent(event);
    fixture.detectChanges();
    expect(event.defaultPrevented).toBe(true);
  }

  function preview(): string | null | undefined {
    return root.querySelector('.preview')?.getAttribute('src');
  }

  function button(text: string): HTMLButtonElement {
    return Array.from(root.querySelectorAll('button')).find((item) =>
      item.textContent?.includes(text),
    )!;
  }

  it('previews a picked photo', () => {
    expect(preview()).toBeUndefined();

    const file = photo();
    pick(file);

    expect(preview()).toBe(OBJECT_URL);
    expect(fixture.componentInstance.file()).toBe(file);
  });

  it('accepts a dropped photo unless it is disabled', () => {
    fixture.componentRef.setInput('disabled', true);
    drop(photo());
    expect(fixture.componentInstance.file()).toBeNull();

    fixture.componentRef.setInput('disabled', false);
    drop(photo('image/webp'));
    expect(fixture.componentInstance.file()).not.toBeNull();
  });

  it('stays highlighted while the photo moves over what is inside the zone', () => {
    const zone = root.querySelector('.drop-zone')!;
    const leaveTo = (relatedTarget: Element): void => {
      zone.dispatchEvent(new MouseEvent('dragleave', { relatedTarget }));
      fixture.detectChanges();
    };
    zone.dispatchEvent(new Event('dragover', { cancelable: true }));
    fixture.detectChanges();

    leaveTo(zone.querySelector('button')!);
    expect(zone.classList).toContain('dragging');

    leaveTo(document.body);
    expect(zone.classList).not.toContain('dragging');
  });

  it('says what it accepts when the drop has no file', () => {
    const event = new Event('drop', { cancelable: true });
    Object.defineProperty(event, 'dataTransfer', { value: { files: [] } });
    root.querySelector('.drop-zone')!.dispatchEvent(event);
    fixture.detectChanges();

    expect(root.querySelector('[role="alert"]')?.textContent).toContain(INVALID_PHOTO_MESSAGE);
  });

  it('keeps the browser from opening a file dropped outside the zone', () => {
    const dropOutside = (types: string[]): Event => {
      const event = new Event('drop', { cancelable: true });
      Object.defineProperty(event, 'dataTransfer', { value: { types, files: [] } });
      document.dispatchEvent(event);
      return event;
    };

    expect(dropOutside(['Files']).defaultPrevented).toBe(true);
    expect(dropOutside(['text/plain']).defaultPrevented).toBe(false);
    expect(fixture.componentInstance.file()).toBeNull();
  });

  it('rejects a wrong type or size and keeps the current photo', () => {
    fixture.componentRef.setInput('savedUrl', SAVED_URL);
    fixture.detectChanges();

    for (const invalid of [photo('image/gif'), photo('image/png', MAX_PHOTO_SIZE_BYTES + 1)]) {
      pick(invalid);
      expect(root.querySelector('[role="alert"]')?.textContent).toContain(INVALID_PHOTO_MESSAGE);
      expect(preview()).toBe(SAVED_URL);
    }

    pick(photo());
    expect(root.querySelector('[role="alert"]')).toBeNull();
    expect(preview()).toBe(OBJECT_URL);
  });

  it('removes both the new and the saved photo', () => {
    fixture.componentRef.setInput('savedUrl', SAVED_URL);
    pick(photo());

    button('Remove').click();
    fixture.detectChanges();

    expect(preview()).toBeUndefined();
    expect(fixture.componentInstance.file()).toBeNull();
    expect(fixture.componentInstance.savedUrl()).toBeNull();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith(OBJECT_URL);
  });
});
