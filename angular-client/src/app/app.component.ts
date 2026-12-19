import { CommonModule } from '@angular/common';
import { Component, inject, OnInit } from '@angular/core';
import { AdminAccessComponent } from './features/admin/admin-access.component';
import { ProfilePanelComponent } from './features/profile/profile-panel.component';
import { StoreOperationsComponent } from './features/store/store-operations.component';
import { AuthService } from './core/auth.service';
import { FeedbackService } from './core/feedback.service';
import { environment } from '../environments/environment';

type MainSection = 'admin' | 'store';

/** Top-level shell: navigation, shared status messages, and feature screens. */
@Component({
  selector: 'retail-root',
  standalone: true,
  imports: [CommonModule, AdminAccessComponent, StoreOperationsComponent, ProfilePanelComponent],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit {
  readonly auth = inject(AuthService);
  readonly feedback = inject(FeedbackService);
  readonly gatewayBaseUrl = environment.gatewayBaseUrl;
  readonly sections: Array<{ id: MainSection; label: string }> = [
    { id: 'admin', label: 'Admin Access' },
    { id: 'store', label: 'Store Operations' }
  ];

  activeSection: MainSection = 'admin';
  profileOpen = false;

  ngOnInit(): void {
    try {
      const savedSection = sessionStorage.getItem('retail.activeView');
      if (savedSection === 'admin' || savedSection === 'store') this.activeSection = savedSection;
    } catch {
      // Browser storage can be disabled; the app still works with the default section.
    }

    const query = new URLSearchParams(window.location.search);
    if (query.get('adminApproval') === 'true' && query.get('token')) this.selectSection('admin');
  }

  get isAuthenticated(): boolean { return this.auth.isAuthenticated; }

  selectSection(section: MainSection): void {
    this.activeSection = section;
    try {
      sessionStorage.setItem('retail.activeView', section);
    } catch {
      // Remembering the section is optional; it remains selected until refresh.
    }
  }
}
