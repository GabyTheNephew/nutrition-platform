import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { UserProfile, UserProfileCreate } from '../models/user-profile.model';
import { environment } from '../../../../environments/environment';

@Injectable({
  providedIn: 'root',
})
export class UserProfileApiService {
  private http = inject(HttpClient);
  private readonly API_URL = `${environment.apiBaseUrl}/user-profile`;

  private profileExistsCache: boolean | null = null;

  hasActiveProfile(): Observable<boolean> {
    if (this.profileExistsCache === true) {
      return of(true);
    }

    return this.getActiveProfile().pipe(
      map(() => {
        this.profileExistsCache = true;
        return true;
      }),
      catchError((err: unknown) => {
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.profileExistsCache = false;
          return of(false);
        }
        return of(true);
      })
    );
  }

  getActiveProfile(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.API_URL}/active`).pipe(
      tap(() => {
        this.profileExistsCache = true;
      })
    );
  }

  getProfileById(profileId: string): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.API_URL}/${profileId}`);
  }

  getProfileByUserId(userId: string): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.API_URL}/user/${userId}`);
  }

  createProfile(profile: UserProfileCreate): Observable<UserProfile> {
    return this.http.post<UserProfile>(this.API_URL, profile).pipe(
      tap(() => {
        this.profileExistsCache = true;
      })
    );
  }

  updateProfile(profileId: string, profile: UserProfileCreate): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${this.API_URL}/${profileId}`, profile).pipe(
      tap(() => {
        this.profileExistsCache = true;
      })
    );
  }

  deleteProfile(profileId: string): Observable<void> {
    return this.http.delete<void>(`${this.API_URL}/${profileId}`).pipe(
      tap(() => {
        this.profileExistsCache = false;
      })
    );
  }
}