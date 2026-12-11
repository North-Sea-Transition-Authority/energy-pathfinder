package uk.co.ogauthority.pathfinder.service.project.selectoperator;

import java.util.Set;
import org.apache.commons.lang3.BooleanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import uk.co.ogauthority.pathfinder.auth.AuthenticatedUserAccount;
import uk.co.ogauthority.pathfinder.exception.PathfinderEntityNotFoundException;
import uk.co.ogauthority.pathfinder.model.entity.project.ProjectDetail;
import uk.co.ogauthority.pathfinder.model.entity.project.ProjectOperator;
import uk.co.ogauthority.pathfinder.model.enums.ValidationType;
import uk.co.ogauthority.pathfinder.model.enums.project.ProjectType;
import uk.co.ogauthority.pathfinder.model.enums.project.tasks.ProjectTask;
import uk.co.ogauthority.pathfinder.model.form.project.selectoperator.ProjectOperatorForm;
import uk.co.ogauthority.pathfinder.model.form.project.selectoperator.ProjectOperatorFormValidator;
import uk.co.ogauthority.pathfinder.service.entityduplication.EntityDuplicationService;
import uk.co.ogauthority.pathfinder.service.project.ProjectOperatorService;
import uk.co.ogauthority.pathfinder.service.project.ProjectService;
import uk.co.ogauthority.pathfinder.service.project.projectcontext.UserToProjectRelationship;
import uk.co.ogauthority.pathfinder.service.project.tasks.ProjectFormSectionService;
import uk.co.ogauthority.pathfinder.service.validation.ValidationService;
import uk.co.ogauthority.pathfinder.util.projectcontext.UserToProjectRelationshipUtil;

@Service
public class SelectOperatorService implements ProjectFormSectionService {

  private final ValidationService validationService;
  private final ProjectOperatorService projectOperatorService;
  private final EntityDuplicationService entityDuplicationService;
  private final ProjectOperatorFormValidator projectOperatorFormValidator;

  @Autowired
  public SelectOperatorService(
      ValidationService validationService,
      ProjectOperatorService projectOperatorService,
      EntityDuplicationService entityDuplicationService,
      ProjectOperatorFormValidator projectOperatorFormValidator
  ) {
    this.validationService = validationService;
    this.projectOperatorService = projectOperatorService;
    this.entityDuplicationService = entityDuplicationService;
    this.projectOperatorFormValidator = projectOperatorFormValidator;
  }

  public ProjectOperator updateProjectOperator(
      ProjectDetail detail,
      ProjectOperatorForm projectOperatorForm,
      AuthenticatedUserAccount user
  ) {
    return projectOperatorService.createOrUpdateProjectOperator(detail, projectOperatorForm, user);
  }

  public BindingResult validate(ProjectOperatorForm form,
                                BindingResult bindingResult) {
    projectOperatorFormValidator.validate(form, bindingResult);
    return validationService.validate(form, bindingResult, ValidationType.FULL);
  }

  /**
   * Get the projectOperator and build the form. Error if projectOperator not found.
   * @param detail detail to build the form for.
   * @return form with detail's associated organisationGroup.
   */
  public ProjectOperatorForm getForm(ProjectDetail detail) {

    final var projectOperator = getProjectOperatorOrError(detail);

    final var form = new ProjectOperatorForm();
    form.setOperator(projectOperator.getOrganisationGroup().getOrgGrpId().toString());
    form.setIsPublishedAsOperator(projectOperator.isPublishedAsOperator());

    if (
        BooleanUtils.isFalse(projectOperator.isPublishedAsOperator())
        &&
        projectOperator.getPublishableOrganisationUnit() != null
    ) {
      form.setPublishableOrganisation(String.valueOf(projectOperator.getPublishableOrganisationUnit().getOuId()));
    }

    return form;
  }

  private ProjectOperator getProjectOperatorOrError(ProjectDetail detail) {
    return projectOperatorService.getProjectOperatorByProjectDetail(detail)
        .orElseThrow(() -> new PathfinderEntityNotFoundException(
            String.format(
                "No ProjectOperator found for detail id: %d", detail.getId()
            )
        ));
  }

  @Override
  public boolean isComplete(ProjectDetail detail) {
    var form = getForm(detail);
    BindingResult bindingResult = new BeanPropertyBindingResult(form, "form");
    bindingResult = validate(form, bindingResult);
    return !bindingResult.hasErrors();
  }

  @Override
  public boolean isTaskValidForProjectDetail(ProjectDetail detail) {
    return ProjectService.isInfrastructureProject(detail);
  }

  @Override
  public void copySectionData(ProjectDetail fromDetail, ProjectDetail toDetail) {
    entityDuplicationService.duplicateEntityAndSetNewParent(
        getProjectOperatorOrError(fromDetail),
        toDetail,
        ProjectOperator.class
    );
  }

  @Override
  public boolean alwaysCopySectionData(ProjectDetail projectDetail) {
    return ProjectType.FORWARD_WORK_PLAN.equals(projectDetail.getProjectType());
  }

  @Override
  public boolean canShowInTaskList(ProjectDetail detail, Set<UserToProjectRelationship> userToProjectRelationships) {
    return isTaskValidForProjectDetail(detail)
        && UserToProjectRelationshipUtil.canAccessProjectTask(ProjectTask.PROJECT_OPERATOR, userToProjectRelationships);
  }

  @Override
  public Set<ProjectType> getSupportedProjectTypes() {
    return Set.of(ProjectType.INFRASTRUCTURE, ProjectType.FORWARD_WORK_PLAN);
  }

  @Override
  public void removeSectionData(ProjectDetail projectDetail) {
    projectOperatorService.deleteProjectOperatorByProjectDetail(projectDetail);
  }

  @Override
  public boolean allowSectionDataCleanUp(ProjectDetail projectDetail) {
    return false;
  }
}
