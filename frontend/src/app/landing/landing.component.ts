import { ChangeDetectionStrategy, Component, OnInit, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { AuthService } from '../core/auth.service';

interface Feature {
  title: string;
  description: string;
}

interface Step {
  title: string;
  description: string;
}

@Component({
  selector: 'app-landing',
  imports: [RouterLink, MatButtonModule],
  templateUrl: './landing.component.html',
  styleUrl: './landing.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LandingComponent implements OnInit {
  private readonly authService = inject(AuthService);

  ngOnInit(): void {
    this.authService.fetchCurrentUser().subscribe();
  }

  protected readonly features: Feature[] = [
    {
      title: 'Passwordless sign-in',
      description: 'No password to remember — we email you a magic link to log in.',
    },
    {
      title: 'AI-powered recommendations',
      description:
        "Tell us the artists you already love and get new ones you probably haven't heard of.",
    },
    {
      title: 'Save for later',
      description: 'Bookmark suggestions worth exploring and revisit them anytime.',
    },
    {
      title: "Block what you don't want",
      description: "Mark artists you never want suggested again — they'll stay out of your way.",
    },
  ];

  protected readonly steps: Step[] = [
    {
      title: 'Like your artists',
      description: 'Add at least three artists you enjoy to get started.',
    },
    {
      title: 'Generate recommendations',
      description: 'Get five new artist suggestions with a genre and a reason for each.',
    },
    {
      title: 'Curate your finds',
      description: 'Save the ones you want to explore and block the rest.',
    },
  ];

  protected readonly ctaTarget = computed(() =>
    this.authService.currentUser() !== null ? '/app/artists' : '/login',
  );

  protected readonly ctaLabel = computed(() =>
    this.authService.currentUser() !== null ? 'Open the app' : 'Get started',
  );
}
