import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { ImagePickerComponent } from './image-picker.component';

describe('ImagePickerComponent', () => {
  it('previews and emits an accepted device image', () => {
    TestBed.configureTestingModule({ imports: [ImagePickerComponent] });
    const fixture = TestBed.createComponent(ImagePickerComponent);
    const picker = fixture.componentInstance;
    const url = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:preview');
    const emit = vi.spyOn(picker.selectedChange, 'emit');
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement;
    const file = new File(['image'], 'meal.png', { type: 'image/png' });
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    input.dispatchEvent(new Event('change'));
    expect(picker.preview()).toBe('blob:preview');
    expect(emit).toHaveBeenCalledWith(file);
    url.mockRestore();
  });

  it('rejects unsupported types and files above the browser upload limit', () => {
    TestBed.configureTestingModule({ imports: [ImagePickerComponent] });
    const fixture = TestBed.createComponent(ImagePickerComponent);
    const picker = fixture.componentInstance;
    const input = document.createElement('input'); input.type = 'file';
    const file = new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'bad.gif', { type: 'image/gif' });
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    picker.selectFile({ target: input } as unknown as Event);
    expect(picker.selected()).toBeNull();
    expect(picker.error()).toContain('up to 2 MiB');
  });

  it('shows the neutral fallback immediately when an existing photo is removed', () => {
    TestBed.configureTestingModule({ imports: [ImagePickerComponent] });
    const fixture = TestBed.createComponent(ImagePickerComponent);
    fixture.componentInstance.existingUrl = '/api/marketplace/listings/example/photo';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).not.toBeNull();
    fixture.componentInstance.clear();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Food photo');
  });
});
