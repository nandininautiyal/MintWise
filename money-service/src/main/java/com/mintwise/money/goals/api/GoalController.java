package com.mintwise.money.goals.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.mintwise.money.config.ApiErrors;
import com.mintwise.money.goals.domain.GoalService;
import com.mintwise.money.goals.domain.GoalView;
import com.mintwise.money.identity.domain.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The caller's savings goals. The user comes from the token via {@link CurrentUser}, never the URL or body. */
@RestController
@Tag(name = "Goals")
@RequestMapping("/api/v1/goals")
class GoalController {

	private final CurrentUser currentUser;

	private final GoalService goalService;

	GoalController(CurrentUser currentUser, GoalService goalService) {
		this.currentUser = currentUser;
		this.goalService = goalService;
	}

	/** 201 Created, with a Location header pointing at the new goal. */
	@Operation(summary = "Create a goal")
	@ApiErrors({ 400 })
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED) // for the docs; ResponseEntity.created sets 201 at runtime too
	ResponseEntity<GoalResponse> create(@Valid @RequestBody CreateGoalRequest request) {
		GoalView goal = goalService.create(currentUser.id(), request.toDetails());
		return ResponseEntity.created(URI.create("/api/v1/goals/" + goal.id())).body(GoalResponse.from(goal));
	}

	/** Goals that are not archived, nearest target date first. */
	@Operation(summary = "List goals that are not archived, nearest target date first")
	@GetMapping
	List<GoalResponse> list() {
		return goalService.list(currentUser.id()).stream().map(GoalResponse::from).toList();
	}

	@Operation(summary = "Get a goal")
	@ApiErrors({ 404 })
	@GetMapping("/{id}")
	GoalResponse get(@PathVariable UUID id) {
		return GoalResponse.from(goalService.get(currentUser.id(), id));
	}

	@Operation(summary = "Replace a goal (send the version you read)")
	@ApiErrors({ 400, 404, 409 })
	@PutMapping("/{id}")
	GoalResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateGoalRequest request) {
		return GoalResponse.from(goalService.update(currentUser.id(), id, request.toDetails(), request.version()));
	}

	/** Archives the goal (the row is kept); 204 No Content. */
	@Operation(summary = "Archive a goal")
	@ApiErrors({ 404 })
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void archive(@PathVariable UUID id) {
		goalService.archive(currentUser.id(), id);
	}

	@Operation(summary = "Monthly amount needed to reach a goal, with the assumptions used")
	@ApiErrors({ 400, 404 })
	@GetMapping("/{id}/plan")
	GoalPlanResponse plan(@PathVariable UUID id) {
		return GoalPlanResponse.from(goalService.plan(currentUser.id(), id));
	}

}
