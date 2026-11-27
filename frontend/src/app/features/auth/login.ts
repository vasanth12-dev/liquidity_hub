import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-login',
  imports: [CommonModule, FormsModule],
  templateUrl: './login.html',
})
export class Login {
  email = '';
  password = '';
  loading = false;
  error = '';

  forgotMode = false;
  forgotEmail = '';
  forgotNotice = '';

  constructor(private auth: AuthService, private router: Router) {}

  submit(): void {
    this.loading = true;
    this.error = '';
    this.auth.login(this.email, this.password).subscribe({
      next: () => {
        this.loading = false;
        this.router.navigate(['/dashboard']);
      },
      error: (err) => {
        this.loading = false;
        this.error = err?.error?.message ?? 'Login failed. Check your credentials.';
      },
    });
  }

  showForgot(): void {
    this.forgotMode = true;
    this.forgotEmail = this.email;
    this.forgotNotice = '';
    this.error = '';
  }

  backToLogin(): void {
    this.forgotMode = false;
    this.forgotNotice = '';
  }

  /**
   * Self-service reset is not exposed by the API yet, so we acknowledge the
   * request and point the user at their treasury administrator.
   */
  requestReset(): void {
    this.forgotNotice =
      'Password resets are handled by your treasury administrator. Please contact them to have the password for ' +
      this.forgotEmail +
      ' reset.';
  }
}
